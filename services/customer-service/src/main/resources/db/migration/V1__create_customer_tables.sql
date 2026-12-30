-- One row per customer that saved an address. The name and the email are only in Keycloak (ADR 0006).
CREATE TABLE customer
(
    -- Keycloak "sub"
    id UUID PRIMARY KEY,
    -- Only one place says which address is the default, so there are never two. Null without addresses.
    default_address_id UUID
);

CREATE TABLE address
(
    id UUID PRIMARY KEY,
    customer_id UUID NOT NULL REFERENCES customer(id),
    -- The name that the customer gives it: "Home"
    name VARCHAR(50) NOT NULL,
    -- Who receives the order
    full_name VARCHAR(100) NOT NULL,
    -- Without spaces: +34600000000
    phone VARCHAR(16) NOT NULL,
    street VARCHAR(200) NOT NULL,
    floor_door VARCHAR(50),
    postal_code VARCHAR(10) NOT NULL,
    city VARCHAR(100) NOT NULL,
    province VARCHAR(100) NOT NULL,
    -- ISO 3166-1. The service decides to which countries the store ships.
    country CHAR(2) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- For the foreign key of the default address. It also finds the addresses of a customer.
    CONSTRAINT uq_address_customer UNIQUE (customer_id, id),
    CONSTRAINT ck_address_phone CHECK (phone ~ '^\+[0-9]{8,15}$'),
    CONSTRAINT ck_address_country CHECK (country ~ '^[A-Z]{2}$')
);

-- With the id of the customer, so the default is always an address of the same customer
ALTER TABLE customer
    ADD CONSTRAINT fk_customer_default_address FOREIGN KEY (id, default_address_id) REFERENCES address(customer_id, id);
