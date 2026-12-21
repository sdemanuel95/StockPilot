CREATE TABLE inventory_stock (
    id               UUID         PRIMARY KEY,
    product_id       UUID         NOT NULL,
    quantity_on_hand INTEGER      NOT NULL,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_inventory_stock_product_id UNIQUE (product_id),
    CONSTRAINT fk_inventory_stock_product FOREIGN KEY (product_id) REFERENCES catalog_product (id),
    CONSTRAINT ck_inventory_stock_quantity_non_negative CHECK (quantity_on_hand >= 0)
);

CREATE INDEX idx_inventory_stock_product_id ON inventory_stock (product_id);
