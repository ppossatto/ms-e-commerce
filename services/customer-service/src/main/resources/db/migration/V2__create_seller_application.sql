-- The application of a customer to become a seller (ADR 0020). One per customer.
CREATE TABLE seller_application
(
    -- Keycloak "sub"
    seller_id UUID PRIMARY KEY,
    status VARCHAR(10) NOT NULL,
    -- The company. Null until the application is sent for the first time.
    legal_name VARCHAR(200),
    store_name VARCHAR(200),
    nif CHAR(9),
    representative VARCHAR(100),
    street VARCHAR(200),
    postal_code VARCHAR(10),
    city VARCHAR(100),
    province VARCHAR(100),
    country CHAR(2),
    email VARCHAR(254),
    phone VARCHAR(16),
    -- Who sent it, from the token. The answer goes to this email (#26).
    applicant_name VARCHAR(255),
    applicant_email VARCHAR(254),
    submitted_at TIMESTAMPTZ,
    rejection_reason VARCHAR(500),
    -- Also when a document changes: it says when the documents are too old
    changed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_seller_application_status CHECK (status IN ('DRAFT', 'SUBMITTED', 'APPROVED', 'REJECTED')),
    CONSTRAINT ck_seller_application_complete CHECK (status = 'DRAFT' OR num_nulls(legal_name, store_name, nif, representative, street, postal_code, city, province, country, email, phone, applicant_email, submitted_at) = 0),
    CONSTRAINT ck_seller_application_reason CHECK ((status = 'REJECTED') = (rejection_reason IS NOT NULL))
);

CREATE TABLE seller_document
(
    seller_id UUID NOT NULL REFERENCES seller_application(seller_id),
    type VARCHAR(20) NOT NULL,
    -- In the private bucket of RustFS
    object_key VARCHAR(255) NOT NULL,
    -- The name that the file had in the computer of the customer. Only to show it.
    file_name VARCHAR(255) NOT NULL,
    content_type VARCHAR(20) NOT NULL,
    size_bytes INTEGER NOT NULL,
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- One of each type
    PRIMARY KEY (seller_id, type),
    CONSTRAINT uq_seller_document_object_key UNIQUE (object_key),
    CONSTRAINT ck_seller_document_type CHECK (type IN ('NIF_CERTIFICATE', 'INCORPORATION_DEED', 'REPRESENTATIVE_ID')),
    CONSTRAINT ck_seller_document_content_type CHECK (content_type IN ('application/pdf', 'image/jpeg', 'image/png')),
    -- 10 MB
    CONSTRAINT ck_seller_document_size CHECK (size_bytes BETWEEN 1 AND 10485760)
);

-- Every change of the status. Nothing changes or deletes a row.
CREATE TABLE seller_application_history
(
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    seller_id UUID NOT NULL REFERENCES seller_application(seller_id),
    status VARCHAR(10) NOT NULL,
    -- Keycloak "sub": the applicant or an admin
    changed_by UUID NOT NULL,
    reason VARCHAR(500),
    changed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX ix_seller_application_history ON seller_application_history(seller_id, id);
