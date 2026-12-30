package com.ppossatto.customer.adapter.out.persistence;

import com.ppossatto.customer.domain.model.Applicant;
import com.ppossatto.customer.domain.model.ApplicationDocument;
import com.ppossatto.customer.domain.model.ApplicationSearch;
import com.ppossatto.customer.domain.model.ApplicationStatus;
import com.ppossatto.customer.domain.model.ApplicationSummary;
import com.ppossatto.customer.domain.model.Company;
import com.ppossatto.customer.domain.model.CompanyAddress;
import com.ppossatto.customer.domain.model.DocumentType;
import com.ppossatto.customer.domain.model.FileType;
import com.ppossatto.customer.domain.model.Nif;
import com.ppossatto.customer.domain.model.Page;
import com.ppossatto.customer.domain.model.SellerApplication;
import com.ppossatto.customer.domain.model.SentApplication;
import com.ppossatto.customer.domain.model.StatusChange;
import com.ppossatto.customer.domain.model.UploadedFile;
import com.ppossatto.customer.domain.port.out.SellerApplicationRepository;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.core.simple.JdbcClient.StatementSpec;
import org.springframework.stereotype.Component;

@Component
class SellerApplicationPersistenceAdapter implements SellerApplicationRepository {

    // A filter that is null does not filter
    private static final String SENT = """
            FROM seller_application
            WHERE status <> 'DRAFT'
            AND (CAST(:text AS text) IS NULL OR store_name ILIKE :text OR nif ILIKE :text)
            AND (CAST(:status AS text) IS NULL OR status = :status)
            """;

    private final JdbcClient db;

    SellerApplicationPersistenceAdapter(JdbcClient db) {
        this.db = db;
    }

    @Override
    public SellerApplication find(UUID sellerId) {
        List<ApplicationDocument> documents = db.sql("""
                        SELECT type, object_key, file_name, size_bytes, uploaded_at
                        FROM seller_document
                        WHERE seller_id = ?
                        ORDER BY type
                        """)
                .param(sellerId)
                .query((row, _) -> new ApplicationDocument(
                        DocumentType.valueOf(row.getString("type")),
                        row.getString("object_key"),
                        row.getString("file_name"),
                        row.getLong("size_bytes"),
                        instant(row, "uploaded_at")))
                .list();
        return db.sql("SELECT * FROM seller_application WHERE seller_id = ?")
                .param(sellerId)
                .query((row, _) -> new SellerApplication(
                        ApplicationStatus.valueOf(row.getString("status")),
                        company(row),
                        instant(row, "submitted_at"),
                        row.getString("rejection_reason"),
                        documents))
                .optional()
                .orElseGet(SellerApplication::empty);
    }

    /** The row is what everyone waits for, so it has to exist also before the first document. */
    @Override
    public SellerApplication lock(UUID sellerId) {
        db.sql("INSERT INTO seller_application (seller_id, status) VALUES (?, 'DRAFT') ON CONFLICT DO NOTHING")
                .param(sellerId)
                .update();
        db.sql("SELECT seller_id FROM seller_application WHERE seller_id = ? FOR UPDATE")
                .param(sellerId)
                .query(UUID.class)
                .single();
        return find(sellerId);
    }

    @Override
    public void saveDocument(UUID sellerId, DocumentType type, String objectKey, FileType fileType, UploadedFile file) {
        db.sql("""
                        INSERT INTO seller_document (seller_id, type, object_key, file_name, content_type, size_bytes)
                        VALUES (?, ?, ?, ?, ?, ?)
                        ON CONFLICT (seller_id, type) DO UPDATE
                        SET object_key = excluded.object_key, file_name = excluded.file_name,
                            content_type = excluded.content_type, size_bytes = excluded.size_bytes, uploaded_at = now()
                        """)
                .params(sellerId, type.name(), objectKey, file.name(), fileType.contentType(), file.size())
                .update();
        db.sql("UPDATE seller_application SET changed_at = now() WHERE seller_id = ?")
                .param(sellerId)
                .update();
    }

    @Override
    public void submit(Applicant applicant, Company company) {
        db.sql("""
                        UPDATE seller_application
                        SET status = 'SUBMITTED', legal_name = ?, store_name = ?, nif = ?, representative = ?,
                            street = ?, postal_code = ?, city = ?, province = ?, country = ?, email = ?, phone = ?,
                            applicant_name = ?, applicant_email = ?, submitted_at = now(), changed_at = now(),
                            rejection_reason = NULL
                        WHERE seller_id = ?
                        """)
                .params(
                        company.legalName(),
                        company.storeName(),
                        company.nif().value(),
                        company.representative(),
                        company.address().street(),
                        company.address().postalCode(),
                        company.address().city(),
                        company.address().province(),
                        company.address().country(),
                        company.email(),
                        company.phone(),
                        applicant.name(),
                        applicant.email(),
                        applicant.id())
                .update();
        db.sql("INSERT INTO seller_application_history (seller_id, status, changed_by) VALUES (?, 'SUBMITTED', ?)")
                .params(applicant.id(), applicant.id())
                .update();
    }

    @Override
    public Page<ApplicationSummary> search(ApplicationSearch search) {
        long total =
                filtered("SELECT count(*) " + SENT, search).query(Long.class).single();
        List<ApplicationSummary> items = filtered(
                        "SELECT seller_id, store_name, legal_name, nif, status, submitted_at " + SENT
                                + "ORDER BY submitted_at DESC, seller_id LIMIT :size OFFSET :offset",
                        search)
                .param("size", search.size())
                .param("offset", (long) search.page() * search.size())
                .query((row, _) -> new ApplicationSummary(
                        row.getObject("seller_id", UUID.class),
                        row.getString("store_name"),
                        row.getString("legal_name"),
                        new Nif(row.getString("nif")),
                        ApplicationStatus.valueOf(row.getString("status")),
                        instant(row, "submitted_at")))
                .list();
        return new Page<>(items, search.page(), search.size(), total);
    }

    @Override
    public Optional<SentApplication> findSent(UUID sellerId) {
        return db.sql("""
                        SELECT applicant_name, applicant_email
                        FROM seller_application
                        WHERE seller_id = ? AND status <> 'DRAFT'
                        """)
                .param(sellerId)
                .query((row, _) ->
                        new Applicant(sellerId, row.getString("applicant_name"), row.getString("applicant_email")))
                .optional()
                .map(applicant -> new SentApplication(applicant, find(sellerId), history(sellerId)));
    }

    private List<StatusChange> history(UUID sellerId) {
        return db.sql("""
                        SELECT status, changed_by, reason, changed_at
                        FROM seller_application_history
                        WHERE seller_id = ?
                        ORDER BY id
                        """)
                .param(sellerId)
                .query((row, _) -> new StatusChange(
                        ApplicationStatus.valueOf(row.getString("status")),
                        row.getObject("changed_by", UUID.class),
                        row.getString("reason"),
                        instant(row, "changed_at")))
                .list();
    }

    private StatementSpec filtered(String sql, ApplicationSearch search) {
        return db.sql(sql)
                .param("text", containing(search.text()))
                .param(
                        "status",
                        search.status() == null ? null : search.status().name());
    }

    /** The characters % and _ of the user are plain text. */
    private static String containing(String text) {
        return text == null || text.isBlank() ? null : "%" + text.strip().replaceAll("([\\\\%_])", "\\\\$1") + "%";
    }

    private static Company company(ResultSet row) throws SQLException {
        if (row.getString("nif") == null) {
            return null;
        }
        return new Company(
                row.getString("legal_name"),
                row.getString("store_name"),
                new Nif(row.getString("nif")),
                row.getString("representative"),
                new CompanyAddress(
                        row.getString("street"),
                        row.getString("postal_code"),
                        row.getString("city"),
                        row.getString("province"),
                        row.getString("country")),
                row.getString("email"),
                row.getString("phone"));
    }

    private static Instant instant(ResultSet row, String column) throws SQLException {
        OffsetDateTime value = row.getObject(column, OffsetDateTime.class);
        return value == null ? null : value.toInstant();
    }
}
