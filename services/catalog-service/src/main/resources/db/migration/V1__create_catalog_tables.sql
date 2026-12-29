-- Catalog tables. The whole model is in docs/diagrams/catalog-domain.drawio.svg:
-- reservations, reviews and appeals arrive with the issues that use them (#18, #14, #34).

CREATE TABLE category
(
    id UUID PRIMARY KEY,
    parent_id UUID REFERENCES category(id),
    name VARCHAR(100) NOT NULL,
    slug VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    status VARCHAR(10) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_category_slug UNIQUE (slug),
    CONSTRAINT ck_category_slug CHECK (slug ~ '^[a-z0-9]+(-[a-z0-9]+)*$'),
    CONSTRAINT ck_category_status CHECK (status IN ('ACTIVE', 'HIDDEN')),
    -- "Two levels at most" (ADR 0002) depends on other rows, so the service checks it
    CONSTRAINT ck_category_parent CHECK (parent_id <> id)
);

-- Copy of the approved sellers, filled by customer.seller-approved.v1 (#21)
CREATE TABLE seller
(
    -- Keycloak "sub"
    id UUID PRIMARY KEY,
    store_name VARCHAR(200) NOT NULL
);

-- Owner of the products created by an admin
INSERT INTO seller (id, store_name)
VALUES ('00000000-0000-4000-8000-000000000000', 'Store');

CREATE TABLE product
(
    id UUID PRIMARY KEY,
    -- No foreign key: an approved seller can create a product before its event arrives (ADR 0012)
    seller_id UUID NOT NULL,
    category_id UUID NOT NULL REFERENCES category(id),
    sku VARCHAR(64) NOT NULL,
    name VARCHAR(200) NOT NULL,
    description VARCHAR(5000) NOT NULL,
    price_cents BIGINT NOT NULL,
    currency CHAR(3) NOT NULL,
    status VARCHAR(10) NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at TIMESTAMPTZ,
    -- Text search in English. A word in the name counts more than one in the description.
    search TSVECTOR GENERATED ALWAYS AS (setweight(to_tsvector('english', name), 'A') || setweight(to_tsvector('english', description), 'B')) STORED,
    CONSTRAINT uq_product_seller_sku UNIQUE (seller_id, sku),
    CONSTRAINT ck_product_price CHECK (price_cents >= 0),
    CONSTRAINT ck_product_currency CHECK (currency = 'EUR'),
    CONSTRAINT ck_product_status CHECK (status IN ('DRAFT', 'ACTIVE', 'HIDDEN'))
);

-- Only the products of the store. The lists of the admin have no index of their own yet.
CREATE INDEX ix_product_newest ON product(created_at DESC, id)
WHERE status = 'ACTIVE'
  AND deleted_at IS NULL;
CREATE INDEX ix_product_price ON product(price_cents, id)
WHERE status = 'ACTIVE'
  AND deleted_at IS NULL;
CREATE INDEX ix_product_category ON product(category_id)
WHERE status = 'ACTIVE'
  AND deleted_at IS NULL;
CREATE INDEX ix_product_search ON product USING GIN(search)
WHERE status = 'ACTIVE'
  AND deleted_at IS NULL;

CREATE TABLE product_image
(
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES product(id),
    -- Never the URL (ADR 0003)
    object_key VARCHAR(255) NOT NULL,
    content_type VARCHAR(20) NOT NULL,
    size_bytes INTEGER NOT NULL,
    -- 0 is the main image
    position SMALLINT NOT NULL,
    CONSTRAINT uq_product_image_object_key UNIQUE (object_key),
    -- Checked at the end of the transaction, so that two images can swap their positions
    CONSTRAINT uq_product_image_position UNIQUE (product_id, position) DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT ck_product_image_content_type CHECK (content_type IN ('image/jpeg', 'image/png', 'image/webp')),
    -- 5 MB
    CONSTRAINT ck_product_image_size CHECK (size_bytes BETWEEN 1 AND 5242880),
    CONSTRAINT ck_product_image_position CHECK (position BETWEEN 0 AND 4)
);

-- Apart from product, so that a sale does not conflict with someone editing the product
CREATE TABLE stock
(
    product_id UUID PRIMARY KEY REFERENCES product(id),
    on_hand INTEGER NOT NULL,
    reserved INTEGER NOT NULL DEFAULT 0,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT ck_stock_on_hand CHECK (on_hand >= 0),
    CONSTRAINT ck_stock_reserved CHECK (reserved BETWEEN 0 AND on_hand)
);

-- A product without reviews has no row. Empty until #14.
CREATE TABLE product_rating
(
    product_id UUID PRIMARY KEY REFERENCES product(id),
    rating_sum BIGINT NOT NULL,
    review_count INTEGER NOT NULL,
    CONSTRAINT ck_product_rating_count CHECK (review_count > 0),
    CONSTRAINT ck_product_rating_sum CHECK (rating_sum BETWEEN review_count AND review_count * 5::BIGINT)
);
