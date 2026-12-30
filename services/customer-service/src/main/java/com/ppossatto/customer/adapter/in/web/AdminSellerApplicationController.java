package com.ppossatto.customer.adapter.in.web;

import com.ppossatto.customer.adapter.in.web.api.AdminSellerApplicationsApi;
import com.ppossatto.customer.adapter.in.web.api.model.AdminSellerApplication;
import com.ppossatto.customer.adapter.in.web.api.model.AdminSellerApplicationPage;
import com.ppossatto.customer.adapter.in.web.api.model.AdminSellerApplicationSummary;
import com.ppossatto.customer.adapter.in.web.api.model.SellerApplicant;
import com.ppossatto.customer.adapter.in.web.api.model.SellerApplicationActor;
import com.ppossatto.customer.adapter.in.web.api.model.SellerApplicationChange;
import com.ppossatto.customer.adapter.in.web.api.model.SellerDocumentLink;
import com.ppossatto.customer.adapter.in.web.api.model.SellerDocumentType;
import com.ppossatto.customer.adapter.in.web.api.model.SentSellerApplicationStatus;
import com.ppossatto.customer.domain.model.ApplicationSearch;
import com.ppossatto.customer.domain.model.ApplicationStatus;
import com.ppossatto.customer.domain.model.ApplicationSummary;
import com.ppossatto.customer.domain.model.DocumentLink;
import com.ppossatto.customer.domain.model.DocumentType;
import com.ppossatto.customer.domain.model.Page;
import com.ppossatto.customer.domain.model.SellerApplication;
import com.ppossatto.customer.domain.model.SentApplication;
import com.ppossatto.customer.domain.model.StatusChange;
import com.ppossatto.customer.domain.port.in.FindSellerApplicationsUseCase;
import com.ppossatto.customer.domain.port.in.OpenSellerDocumentUseCase;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AdminSellerApplicationController implements AdminSellerApplicationsApi {

    private final FindSellerApplicationsUseCase findApplications;
    private final OpenSellerDocumentUseCase openDocument;

    AdminSellerApplicationController(
            FindSellerApplicationsUseCase findApplications, OpenSellerDocumentUseCase openDocument) {
        this.findApplications = findApplications;
        this.openDocument = openDocument;
    }

    @Override
    public ResponseEntity<AdminSellerApplicationPage> listAdminSellerApplications(
            String q, SentSellerApplicationStatus status, Integer page, Integer size) {
        Page<ApplicationSummary> found = findApplications.search(
                new ApplicationSearch(q, status == null ? null : ApplicationStatus.valueOf(status.name()), page, size));
        return ResponseEntity.ok(new AdminSellerApplicationPage(
                found.items().stream()
                        .map(AdminSellerApplicationController::toResponse)
                        .toList(),
                found.number(),
                found.size(),
                found.totalItems(),
                found.totalPages()));
    }

    @Override
    public ResponseEntity<AdminSellerApplication> getAdminSellerApplication(UUID applicationId) {
        return ResponseEntity.ok(toResponse(findApplications.find(applicationId)));
    }

    @Override
    public ResponseEntity<SellerDocumentLink> getSellerDocumentLink(UUID applicationId, SellerDocumentType type) {
        DocumentLink link = openDocument.open(applicationId, DocumentType.valueOf(type.name()));
        return ResponseEntity.ok(
                new SellerDocumentLink(link.url(), SellerApplicationController.toResponse(link.expiresAt())));
    }

    private static AdminSellerApplicationSummary toResponse(ApplicationSummary summary) {
        return new AdminSellerApplicationSummary(
                summary.id(),
                summary.storeName(),
                summary.legalName(),
                summary.nif().value(),
                toResponse(summary.status()),
                SellerApplicationController.toResponse(summary.submittedAt()));
    }

    private static AdminSellerApplication toResponse(SentApplication sent) {
        SellerApplication application = sent.application();
        UUID id = sent.applicant().id();
        return new AdminSellerApplication(
                id,
                toResponse(application.status()),
                new SellerApplicant(sent.applicant().name(), sent.applicant().email()),
                SellerApplicationController.toResponse(application.company()),
                SellerApplicationController.toResponse(application.submittedAt()),
                application.rejectionReason(),
                application.documents().stream()
                        .map(SellerApplicationController::toResponse)
                        .toList(),
                sent.history().stream().map(change -> toResponse(change, id)).toList());
    }

    private static SellerApplicationChange toResponse(StatusChange change, UUID applicantId) {
        return new SellerApplicationChange(
                toResponse(change.status()),
                change.changedBy().equals(applicantId)
                        ? SellerApplicationActor.APPLICANT
                        : SellerApplicationActor.ADMIN,
                SellerApplicationController.toResponse(change.changedAt()),
                change.reason());
    }

    private static SentSellerApplicationStatus toResponse(ApplicationStatus status) {
        return SentSellerApplicationStatus.valueOf(status.name());
    }
}
