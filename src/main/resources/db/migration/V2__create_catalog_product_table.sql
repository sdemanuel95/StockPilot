CREATE TABLE catalog_product (
    id              UUID            PRIMARY KEY,
    sku             VARCHAR(64)     NOT NULL,
    name            VARCHAR(200)    NOT NULL,
    description     VARCHAR(1000),
    unit_price      NUMERIC(12, 2)  NOT NULL,
    status          VARCHAR(20)     NOT NULL,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT NOW(),
    CONSTRAINT uk_catalog_product_sku UNIQUE (sku),
    CONSTRAINT ck_catalog_product_unit_price_positive CHECK (unit_price >= 0),
    CONSTRAINT ck_catalog_product_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_catalog_product_status ON catalog_product (status);
