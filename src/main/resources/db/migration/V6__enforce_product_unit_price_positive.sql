ALTER TABLE catalog_product DROP CONSTRAINT IF EXISTS ck_catalog_product_unit_price_positive;

ALTER TABLE catalog_product
    ADD CONSTRAINT ck_catalog_product_unit_price_positive CHECK (unit_price > 0);
