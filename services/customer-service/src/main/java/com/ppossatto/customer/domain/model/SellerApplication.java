package com.ppossatto.customer.domain.model;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

/**
 * @param company null until it is sent for the first time
 * @param submittedAt the last time that it was sent, or null
 * @param rejectionReason only when it is rejected
 */
public record SellerApplication(
        ApplicationStatus status,
        Company company,
        Instant submittedAt,
        String rejectionReason,
        List<ApplicationDocument> documents) {

    /** What a customer has before doing anything. */
    public static SellerApplication empty() {
        return new SellerApplication(ApplicationStatus.DRAFT, null, null, null, List.of());
    }

    /** While an admin reviews it, nothing changes. */
    public void checkEditable() {
        switch (status) {
            case SUBMITTED -> throw new ConflictException("The application is in review");
            case APPROVED -> throw new ConflictException("The application is already approved");
            case DRAFT, REJECTED -> {
                // It can change
            }
        }
    }

    public void checkDocuments() {
        for (DocumentType type : DocumentType.values()) {
            if (document(type).isEmpty()) {
                throw new BusinessRuleException("Missing document: " + type);
            }
        }
    }

    public Optional<ApplicationDocument> document(DocumentType type) {
        return documents.stream().filter(document -> document.type() == type).findFirst();
    }
}
