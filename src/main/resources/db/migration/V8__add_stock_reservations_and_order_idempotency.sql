-- Stage 4: stock reservations (holds) and order creation idempotency.
-- Additive migration: V1-V7 remain unchanged.

ALTER TABLE inventory_balance
    ADD COLUMN reserved_quantity BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_inventory_balance_reserved_non_negative CHECK (reserved_quantity >= 0),
    ADD CONSTRAINT ck_inventory_balance_reserved_not_exceed_quantity CHECK (reserved_quantity <= quantity);

ALTER TABLE inventory_movement
    ADD COLUMN previous_reserved BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN new_reserved BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT ck_inventory_movement_previous_reserved_non_negative CHECK (previous_reserved >= 0),
    ADD CONSTRAINT ck_inventory_movement_new_reserved_non_negative CHECK (new_reserved >= 0);

ALTER TABLE inventory_movement DROP CONSTRAINT ck_inventory_movement_type;
ALTER TABLE inventory_movement
    ADD CONSTRAINT ck_inventory_movement_type
    CHECK (movement_type IN ('INITIALIZATION', 'RECEIPT', 'ADJUSTMENT_INCREASE', 'ADJUSTMENT_DECREASE',
                             'RESERVATION', 'RESERVATION_CONSUME', 'RESERVATION_RELEASE'));

ALTER TABLE orders
    ADD COLUMN idempotency_key VARCHAR(100),
    ADD CONSTRAINT uk_orders_idempotency_key UNIQUE (idempotency_key);
