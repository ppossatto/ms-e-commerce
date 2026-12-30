package com.ppossatto.customer.application;

import com.ppossatto.customer.domain.model.ApplicationSearch;
import com.ppossatto.customer.domain.model.ApplicationSummary;
import com.ppossatto.customer.domain.model.DocumentLink;
import com.ppossatto.customer.domain.model.DocumentType;
import com.ppossatto.customer.domain.model.NotFoundException;
import com.ppossatto.customer.domain.model.Page;
import com.ppossatto.customer.domain.model.SentApplication;
import com.ppossatto.customer.domain.port.in.FindSellerApplicationsUseCase;
import com.ppossatto.customer.domain.port.in.OpenSellerDocumentUseCase;
import com.ppossatto.customer.domain.port.out.DocumentStorage;
import com.ppossatto.customer.domain.port.out.SellerApplicationRepository;
import java.util.UUID;

/** What the admin does with the applications (ADR 0020). */
public class ApplicationReviewService implements FindSellerApplicationsUseCase, OpenSellerDocumentUseCase {

    private final SellerApplicationRepository repository;
    private final DocumentStorage storage;

    public ApplicationReviewService(SellerApplicationRepository repository, DocumentStorage storage) {
        this.repository = repository;
        this.storage = storage;
    }

    @Override
    public Page<ApplicationSummary> search(ApplicationSearch search) {
        return repository.search(search);
    }

    @Override
    public SentApplication find(UUID sellerId) {
        return repository.findSent(sellerId).orElseThrow(() -> new NotFoundException("Application not found"));
    }

    @Override
    public DocumentLink open(UUID sellerId, DocumentType type) {
        return find(sellerId)
                .application()
                .document(type)
                .map(storage::link)
                .orElseThrow(() -> new NotFoundException("Document not found"));
    }
}
