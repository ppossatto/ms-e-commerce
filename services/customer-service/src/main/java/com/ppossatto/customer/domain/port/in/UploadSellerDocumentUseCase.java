package com.ppossatto.customer.domain.port.in;

import com.ppossatto.customer.domain.model.ApplicationDocument;
import com.ppossatto.customer.domain.model.DocumentType;
import com.ppossatto.customer.domain.model.UploadedFile;
import java.util.UUID;

public interface UploadSellerDocumentUseCase {

    /** It replaces the document of the same type. */
    ApplicationDocument upload(UUID sellerId, DocumentType type, UploadedFile file);
}
