-- Units kept for an order that is not paid yet (ADR 0001). While it is PENDING, they are part of stock.reserved.
CREATE TABLE stock_reservation
(
    -- Of order-service. An order has one reservation at most.
    order_id UUID PRIMARY KEY,
    status VARCHAR(10) NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_stock_reservation_status CHECK (status IN ('PENDING', 'CONFIRMED', 'RELEASED'))
);

-- For the job that releases the expired ones
CREATE INDEX ix_stock_reservation_pending ON stock_reservation(expires_at) WHERE status = 'PENDING';

CREATE TABLE stock_reservation_item
(
    order_id UUID NOT NULL REFERENCES stock_reservation(order_id),
    product_id UUID NOT NULL REFERENCES stock(product_id),
    quantity INTEGER NOT NULL,
    PRIMARY KEY (order_id, product_id),
    CONSTRAINT ck_stock_reservation_item_quantity CHECK (quantity > 0)
);
