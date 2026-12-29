-- History of the stock changes made by an admin. Nothing changes or deletes a row.
CREATE TABLE stock_adjustment
(
    -- The Idempotency-Key of the request: a repeated one finds its first result here
    id UUID PRIMARY KEY,
    product_id UUID NOT NULL REFERENCES stock(product_id),
    delta INTEGER NOT NULL,
    reason VARCHAR(200),
    -- Keycloak "sub" of the admin
    adjusted_by UUID NOT NULL,
    -- The stock after the adjustment
    on_hand INTEGER NOT NULL,
    reserved INTEGER NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_stock_adjustment_delta CHECK (delta <> 0)
);
