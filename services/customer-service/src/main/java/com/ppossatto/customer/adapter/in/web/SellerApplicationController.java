package com.ppossatto.customer.adapter.in.web;

import com.ppossatto.customer.adapter.in.web.api.SellerApplicationApi;
import com.ppossatto.customer.adapter.in.web.api.model.SellerApplication;
import com.ppossatto.customer.adapter.in.web.api.model.SellerApplicationStatus;
import com.ppossatto.customer.adapter.in.web.api.model.SellerCompany;
import com.ppossatto.customer.adapter.in.web.api.model.SellerCompanyAddress;
import com.ppossatto.customer.adapter.in.web.api.model.SellerDocument;
import com.ppossatto.customer.adapter.in.web.api.model.SellerDocumentType;
import com.ppossatto.customer.adapter.in.web.api.model.SubmitSellerApplicationRequest;
import com.ppossatto.customer.domain.model.ApplicationDocument;
import com.ppossatto.customer.domain.model.Company;
import com.ppossatto.customer.domain.model.CompanyAddress;
import com.ppossatto.customer.domain.model.DocumentType;
import com.ppossatto.customer.domain.model.Nif;
import com.ppossatto.customer.domain.model.UploadedFile;
import com.ppossatto.customer.domain.port.in.GetSellerApplicationUseCase;
import com.ppossatto.customer.domain.port.in.SubmitSellerApplicationUseCase;
import com.ppossatto.customer.domain.port.in.UploadSellerDocumentUseCase;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
class SellerApplicationController implements SellerApplicationApi {

    private final GetSellerApplicationUseCase getApplication;
    private final UploadSellerDocumentUseCase uploadDocument;
    private final SubmitSellerApplicationUseCase submitApplication;
    private final CurrentUser currentUser;

    SellerApplicationController(
            GetSellerApplicationUseCase getApplication,
            UploadSellerDocumentUseCase uploadDocument,
            SubmitSellerApplicationUseCase submitApplication,
            CurrentUser currentUser) {
        this.getApplication = getApplication;
        this.uploadDocument = uploadDocument;
        this.submitApplication = submitApplication;
        this.currentUser = currentUser;
    }

    @Override
    public ResponseEntity<SellerApplication> getSellerApplication() {
        return ResponseEntity.ok(toResponse(getApplication.get(currentUser.id())));
    }

    @Override
    public ResponseEntity<SellerDocument> uploadSellerDocument(SellerDocumentType type, MultipartFile file) {
        ApplicationDocument saved = uploadDocument.upload(
                currentUser.id(),
                DocumentType.valueOf(type.name()),
                new UploadedFile(file.getOriginalFilename(), file.getSize(), file::getInputStream));
        return ResponseEntity.ok(toResponse(saved));
    }

    @Override
    public ResponseEntity<SellerApplication> submitSellerApplication(SubmitSellerApplicationRequest request) {
        return ResponseEntity.ok(toResponse(submitApplication.submit(
                currentUser.applicant(), toDomain(request.company()), request.acceptsTerms())));
    }

    private static Company toDomain(SellerCompany company) {
        SellerCompanyAddress address = company.address();
        return new Company(
                company.legalName(),
                company.storeName(),
                new Nif(company.nif()),
                company.representative(),
                new CompanyAddress(
                        address.street(), address.postalCode(), address.city(), address.province(), address.country()),
                company.email(),
                company.phone());
    }

    private static SellerApplication toResponse(com.ppossatto.customer.domain.model.SellerApplication application) {
        return new SellerApplication(
                SellerApplicationStatus.valueOf(application.status().name()),
                application.company() == null ? null : toResponse(application.company()),
                application.submittedAt() == null ? null : toResponse(application.submittedAt()),
                application.rejectionReason(),
                application.documents().stream()
                        .map(SellerApplicationController::toResponse)
                        .toList());
    }

    private static SellerCompany toResponse(Company company) {
        CompanyAddress address = company.address();
        return new SellerCompany(
                company.legalName(),
                company.storeName(),
                company.nif().value(),
                company.representative(),
                new SellerCompanyAddress(
                        address.street(), address.postalCode(), address.city(), address.province(), address.country()),
                company.email(),
                company.phone());
    }

    private static SellerDocument toResponse(ApplicationDocument document) {
        return new SellerDocument(
                SellerDocumentType.valueOf(document.type().name()),
                document.fileName(),
                document.size(),
                toResponse(document.uploadedAt()));
    }

    private static OffsetDateTime toResponse(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }
}
