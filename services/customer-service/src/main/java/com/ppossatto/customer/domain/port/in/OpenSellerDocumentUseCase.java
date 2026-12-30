package com.ppossatto.customer.domain.port.in;

import com.ppossatto.customer.domain.model.DocumentLink;
import com.ppossatto.customer.domain.model.DocumentType;
import java.util.UUID;

public interface OpenSellerDocumentUseCase {

    DocumentLink open(UUID sellerId, DocumentType type);
}
