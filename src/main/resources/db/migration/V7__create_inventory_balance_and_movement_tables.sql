-- New inventory model: balance + append-only movement history.
-- Legacy table inventory_stock (V3) is retained for migration compatibility; new code uses these tables.

CREATE TABLE inventory_balance (
    id          UUID        PRIMARY KEY,
    product_id  UUID        NOT NULL,
    quantity    BIGINT      NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    version     BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uk_inventory_balance_product_id UNIQUE (product_id),
    CONSTRAINT ck_inventory_balance_quantity_non_negative CHECK (quantity >= 0)
);

CREATE INDEX idx_inventory_balance_product_id ON inventory_balance (product_id);

CREATE TABLE inventory_movement (
    id               UUID         PRIMARY KEY,
    product_id       UUID         NOT NULL,
    movement_type    VARCHAR(30)  NOT NULL,
    quantity         BIGINT       NOT NULL,
    previous_balance BIGINT       NOT NULL,
    new_balance      BIGINT       NOT NULL,
    reason           VARCHAR(500),
    reference        VARCHAR(100),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_inventory_movement_quantity_positive CHECK (quantity > 0),
    CONSTRAINT ck_inventory_movement_previous_non_negative CHECK (previous_balance >= 0),
    CONSTRAINT ck_inventory_movement_new_non_negative CHECK (new_balance >= 0),
    CONSTRAINT ck_inventory_movement_type CHECK (movement_type IN ('INITIALIZATION', 'RECEIPT', 'ADJUSTMENT_INCREASE', 'ADJUSTMENT_DECREASE'))
);

CREATE INDEX idx_inventory_movement_product_created_at ON inventory_movement (product_id, created_at DESC);

-- Best-effort backfill from legacy inventory_stock so existing balances remain visible.
INSERT INTO inventory_balance (id, product_id, quantity, created_at, updated_at, version)
SELECT id, product_id, quantity_on_hand, created_at, updated_at, 0
FROM inventory_stock
ON CONFLICT (product_id) DO NOTHING;

INSERT INTO inventory_movement (id, product_id, movement_type, quantity, previous_balance, new_balance, reason, reference, created_at)
SELECT gen_random_uuid(), product_id, 'INITIALIZATION', quantity_on_hand, 0, quantity_on_hand,
       'Migrated from legacy inventory_stock', 'MIGRATION-V7', created_at
FROM inventory_stock
WHERE quantity_on_hand > 0
  AND NOT EXISTS (SELECT 1 FROM inventory_movement m WHERE m.product_id = inventory_stock.product_id);
