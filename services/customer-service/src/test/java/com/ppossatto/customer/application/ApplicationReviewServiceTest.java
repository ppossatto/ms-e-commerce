package com.ppossatto.customer.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.BDDMockito.given;

import com.ppossatto.customer.domain.model.Applicant;
import com.ppossatto.customer.domain.model.ApplicationDocument;
import com.ppossatto.customer.domain.model.ApplicationStatus;
import com.ppossatto.customer.domain.model.DocumentLink;
import com.ppossatto.customer.domain.model.DocumentType;
import com.ppossatto.customer.domain.model.NotFoundException;
import com.ppossatto.customer.domain.model.SellerApplication;
import com.ppossatto.customer.domain.model.SentApplication;
import com.ppossatto.customer.domain.port.out.DocumentStorage;
import com.ppossatto.customer.domain.port.out.SellerApplicationRepository;
import java.net.URI;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** The search and the real links are in SellerApplicationFlowIT. */
@ExtendWith(MockitoExtension.class)
class ApplicationReviewServiceTest {

    private static final UUID CARLA = UUID.randomUUID();
    private static final ApplicationDocument DNI =
            new ApplicationDocument(DocumentType.REPRESENTATIVE_ID, CARLA + "/1.png", "dni.png", 8, Instant.EPOCH);

    @Mock
    SellerApplicationRepository repository;

    @Mock
    DocumentStorage storage;

    @InjectMocks
    ApplicationReviewService service;

    @Test
    void opensTheDocumentOfTheType() {
        DocumentLink link = new DocumentLink(URI.create("https://files.example.com/1.png"), Instant.EPOCH);
        given(repository.findSent(CARLA)).willReturn(Optional.of(withOnlyTheDni()));
        given(storage.link(DNI)).willReturn(link);

        assertThat(service.open(CARLA, DocumentType.REPRESENTATIVE_ID)).isEqualTo(link);
    }

    @Test
    void whatDoesNotExistIsNotFound() {
        given(repository.findSent(CARLA)).willReturn(Optional.of(withOnlyTheDni()), Optional.empty());

        assertThatExceptionOfType(NotFoundException.class)
                .isThrownBy(() -> service.open(CARLA, DocumentType.NIF_CERTIFICATE))
                .withMessage("Document not found");
        assertThatExceptionOfType(NotFoundException.class)
                .isThrownBy(() -> service.open(CARLA, DocumentType.REPRESENTATIVE_ID))
                .withMessage("Application not found");
    }

    private static SentApplication withOnlyTheDni() {
        return new SentApplication(
                new Applicant(CARLA, "Carla Customer", "carla@example.com"),
                new SellerApplication(ApplicationStatus.REJECTED, null, Instant.EPOCH, "Not readable", List.of(DNI)),
                List.of());
    }
}
