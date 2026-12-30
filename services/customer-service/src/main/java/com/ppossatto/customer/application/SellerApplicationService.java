package com.ppossatto.customer.application;

import com.ppossatto.customer.domain.model.Applicant;
import com.ppossatto.customer.domain.model.ApplicationDocument;
import com.ppossatto.customer.domain.model.BusinessRuleException;
import com.ppossatto.customer.domain.model.Company;
import com.ppossatto.customer.domain.model.DocumentType;
import com.ppossatto.customer.domain.model.FileType;
import com.ppossatto.customer.domain.model.SellerApplication;
import com.ppossatto.customer.domain.model.UploadedFile;
import com.ppossatto.customer.domain.port.in.GetSellerApplicationUseCase;
import com.ppossatto.customer.domain.port.in.SubmitSellerApplicationUseCase;
import com.ppossatto.customer.domain.port.in.UploadSellerDocumentUseCase;
import com.ppossatto.customer.domain.port.out.DocumentStorage;
import com.ppossatto.customer.domain.port.out.SellerApplicationRepository;
import com.ppossatto.customer.domain.port.out.Transactions;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Optional;
import java.util.UUID;

/** What the customer does with its own application (ADR 0020). */
public class SellerApplicationService
        implements GetSellerApplicationUseCase, UploadSellerDocumentUseCase, SubmitSellerApplicationUseCase {

    private final SellerApplicationRepository repository;
    private final DocumentStorage storage;
    private final Transactions transactions;

    public SellerApplicationService(
            SellerApplicationRepository repository, DocumentStorage storage, Transactions transactions) {
        this.repository = repository;
        this.storage = storage;
        this.transactions = transactions;
    }

    @Override
    public SellerApplication get(UUID sellerId) {
        return repository.find(sellerId);
    }

    /** The storage and the database share no transaction, so a file without a row is possible, never the opposite. */
    @Override
    public ApplicationDocument upload(UUID sellerId, DocumentType type, UploadedFile file) {
        FileType fileType = typeOf(file);
        repository.find(sellerId).checkEditable(); // before the upload, to reject what will fail anyway

        String key = "%s/%s.%s".formatted(sellerId, UUID.randomUUID(), fileType.extension());
        storage.store(key, fileType, file); // outside the transaction: a slow upload does not hold a connection
        Optional<ApplicationDocument> replaced;
        try {
            replaced = transactions.run(() -> {
                SellerApplication application = repository.lock(sellerId);
                application.checkEditable(); // again: it may have been sent meanwhile
                repository.saveDocument(sellerId, type, key, fileType, file);
                return application.document(type);
            });
        } catch (RuntimeException e) {
            storage.delete(key);
            throw e;
        }
        replaced.map(ApplicationDocument::objectKey).ifPresent(storage::delete); // after the commit
        return repository.find(sellerId).document(type).orElseThrow();
    }

    @Override
    public SellerApplication submit(Applicant applicant, Company company, boolean acceptsTerms) {
        if (!acceptsTerms) {
            throw new BusinessRuleException("Accept the terms for sellers");
        }
        company.check();
        return transactions.run(() -> {
            SellerApplication application = repository.lock(applicant.id());
            application.checkEditable();
            application.checkDocuments();
            repository.submit(applicant, company);
            return repository.find(applicant.id());
        });
    }

    private static FileType typeOf(UploadedFile file) {
        try (InputStream content = file.content().open()) {
            return FileType.of(content.readNBytes(FileType.SIGNATURE_LENGTH))
                    .orElseThrow(() -> new BusinessRuleException("The file is not a PDF, JPEG or PNG"));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
