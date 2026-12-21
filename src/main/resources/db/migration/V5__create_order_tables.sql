CREATE TABLE orders (
    id           UUID         PRIMARY KEY,
    customer_id  UUID         NOT NULL,
    status       VARCHAR(20)  NOT NULL,
    total_amount NUMERIC(12, 2) NOT NULL,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT fk_orders_customer FOREIGN KEY (customer_id) REFERENCES customer (id),
    CONSTRAINT ck_orders_status CHECK (status IN ('CREATED', 'CONFIRMED', 'CANCELLED')),
    CONSTRAINT ck_orders_total_amount_non_negative CHECK (total_amount >= 0)
);

CREATE INDEX idx_orders_customer_id ON orders (customer_id);
CREATE INDEX idx_orders_status ON orders (status);

CREATE TABLE order_item (
    id           UUID         PRIMARY KEY,
    order_id     UUID         NOT NULL,
    product_id   UUID         NOT NULL,
    product_sku  VARCHAR(64)  NOT NULL,
    product_name VARCHAR(200) NOT NULL,
    unit_price   NUMERIC(12, 2) NOT NULL,
    quantity     INTEGER      NOT NULL,
    line_total   NUMERIC(12, 2) NOT NULL,
    CONSTRAINT uk_order_item_order_product UNIQUE (order_id, product_id),
    CONSTRAINT fk_order_item_order FOREIGN KEY (order_id) REFERENCES orders (id) ON DELETE CASCADE,
    CONSTRAINT fk_order_item_product FOREIGN KEY (product_id) REFERENCES catalog_product (id),
    CONSTRAINT ck_order_item_quantity_positive CHECK (quantity > 0),
    CONSTRAINT ck_order_item_unit_price_non_negative CHECK (unit_price >= 0),
    CONSTRAINT ck_order_item_line_total_non_negative CHECK (line_total >= 0)
);

CREATE INDEX idx_order_item_order_id ON order_item (order_id);
CREATE INDEX idx_order_item_product_id ON order_item (product_id);
