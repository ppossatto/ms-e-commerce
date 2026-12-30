package com.ppossatto.customer.domain.port.out;

import com.ppossatto.customer.domain.model.Applicant;
import com.ppossatto.customer.domain.model.ApplicationSearch;
import com.ppossatto.customer.domain.model.ApplicationSummary;
import com.ppossatto.customer.domain.model.Company;
import com.ppossatto.customer.domain.model.DocumentType;
import com.ppossatto.customer.domain.model.FileType;
import com.ppossatto.customer.domain.model.Page;
import com.ppossatto.customer.domain.model.SellerApplication;
import com.ppossatto.customer.domain.model.SentApplication;
import com.ppossatto.customer.domain.model.UploadedFile;
import java.util.Optional;
import java.util.UUID;

public interface SellerApplicationRepository {

    /** An empty draft when there is none. */
    SellerApplication find(UUID sellerId);

    /** Like find, but nobody else changes this application until the transaction ends. It creates the draft. */
    SellerApplication lock(UUID sellerId);

    /** It replaces the document of the same type. */
    void saveDocument(UUID sellerId, DocumentType type, String objectKey, FileType fileType, UploadedFile file);

    /** Saves the company, changes the status and adds it to the history. */
    void submit(Applicant applicant, Company company);

    /** Without the drafts. The last ones sent are first. */
    Page<ApplicationSummary> search(ApplicationSearch search);

    /** Empty also when it is a draft. */
    Optional<SentApplication> findSent(UUID sellerId);
}
