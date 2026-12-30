package com.ppossatto.customer.application;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;

import com.ppossatto.customer.domain.model.Applicant;
import com.ppossatto.customer.domain.model.ApplicationDocument;
import com.ppossatto.customer.domain.model.ApplicationStatus;
import com.ppossatto.customer.domain.model.BusinessRuleException;
import com.ppossatto.customer.domain.model.Company;
import com.ppossatto.customer.domain.model.CompanyAddress;
import com.ppossatto.customer.domain.model.ConflictException;
import com.ppossatto.customer.domain.model.DocumentType;
import com.ppossatto.customer.domain.model.Nif;
import com.ppossatto.customer.domain.model.SellerApplication;
import com.ppossatto.customer.domain.model.UploadedFile;
import com.ppossatto.customer.domain.port.out.DocumentStorage;
import com.ppossatto.customer.domain.port.out.SellerApplicationRepository;
import com.ppossatto.customer.domain.port.out.Transactions;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** The rules. What needs the database or the storage is in SellerApplicationFlowIT. */
@ExtendWith(MockitoExtension.class)
class SellerApplicationServiceTest {

    private static final Applicant CARLA = new Applicant(UUID.randomUUID(), "Carla Customer", "carla@example.com");
    private static final UploadedFile PDF = file("%PDF-1.7");

    @Mock
    SellerApplicationRepository repository;

    @Mock
    DocumentStorage storage;

    SellerApplicationService service;

    @BeforeEach
    void setUp() {
        service = new SellerApplicationService(repository, storage, new Transactions() {
            @Override
            public <T> T run(Supplier<T> work) {
                return work.get();
            }
        });
    }

    @Test
    void anotherKindOfFileIsNeverStored() {
        assertThatExceptionOfType(BusinessRuleException.class).isThrownBy(() -> upload(file("<svg/>")));

        then(storage).shouldHaveNoInteractions();
    }

    @ParameterizedTest
    @EnumSource(
            value = ApplicationStatus.class,
            names = {"SUBMITTED", "APPROVED"})
    void nothingChangesDuringTheReviewOrAfterTheApproval(ApplicationStatus status) {
        given(repository.find(CARLA.id())).willReturn(application(status, DocumentType.values()));
        given(repository.lock(CARLA.id())).willReturn(application(status, DocumentType.values()));

        assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> upload(PDF));
        assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> submit("B12345674", "ES", true));

        then(storage).shouldHaveNoInteractions();
        then(repository).should(never()).submit(any(), any());
    }

    @Test
    void anApplicationSentDuringTheUploadDoesNotKeepTheFile() {
        given(repository.find(CARLA.id())).willReturn(SellerApplication.empty());
        given(repository.lock(CARLA.id())).willReturn(application(ApplicationStatus.SUBMITTED));

        assertThatExceptionOfType(ConflictException.class).isThrownBy(() -> upload(PDF));

        then(storage).should().delete(any());
        then(repository).should(never()).saveDocument(any(), any(), any(), any(), any());
    }

    @Test
    void theFileIsDeletedWhenTheDatabaseFails() {
        given(repository.find(CARLA.id())).willReturn(SellerApplication.empty());
        given(repository.lock(CARLA.id())).willReturn(SellerApplication.empty());
        willThrow(new IllegalStateException("database"))
                .given(repository)
                .saveDocument(any(), any(), any(), any(), any());

        assertThatThrownBy(() -> upload(PDF)).hasMessage("database");

        then(storage).should().delete(any());
    }

    @ParameterizedTest
    @EnumSource(DocumentType.class)
    void theThreeDocumentsAreNeeded(DocumentType missing) {
        DocumentType[] others =
                Stream.of(DocumentType.values()).filter(type -> type != missing).toArray(DocumentType[]::new);
        given(repository.lock(CARLA.id())).willReturn(application(ApplicationStatus.DRAFT, others));

        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> submit("B12345674", "ES", true))
                .withMessage("Missing document: " + missing);
    }

    @Test
    void theDataHasToBeRight() {
        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> submit("B12345678", "ES", true))
                .withMessageContaining("NIF");
        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> submit("B12345674", "PT", true))
                .withMessage("Only companies in Spain can sell");
        assertThatExceptionOfType(BusinessRuleException.class)
                .isThrownBy(() -> submit("B12345674", "ES", false))
                .withMessage("Accept the terms for sellers");

        then(repository).shouldHaveNoInteractions();
    }

    private void upload(UploadedFile file) {
        service.upload(CARLA.id(), DocumentType.NIF_CERTIFICATE, file);
    }

    private void submit(String nif, String country, boolean acceptsTerms) {
        CompanyAddress address = new CompanyAddress("Alcalá 100", "28009", "Madrid", "Madrid", country);
        Company company = new Company(
                "Acme S.L.", "Acme", new Nif(nif), "Laura Martín", address, "sales@acme.example", "+34600000000");
        service.submit(CARLA, company, acceptsTerms);
    }

    private static SellerApplication application(ApplicationStatus status, DocumentType... documents) {
        return new SellerApplication(
                status,
                null,
                null,
                null,
                Stream.of(documents)
                        .map(type -> new ApplicationDocument(type, type + ".pdf", "file.pdf", 8, Instant.EPOCH))
                        .toList());
    }

    private static UploadedFile file(String content) {
        byte[] bytes = content.getBytes(StandardCharsets.US_ASCII);
        return new UploadedFile("file.pdf", bytes.length, () -> new ByteArrayInputStream(bytes));
    }
}
