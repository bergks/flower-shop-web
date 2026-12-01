-- V6 enforces the same allowed statuses; the callback preserves the V1 check until here.
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_status_check_legacy;

-- V2's range checks include the lower bounds from V1.
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_quantity_check;
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_total_price_check;
ALTER TABLE bouquets DROP CONSTRAINT IF EXISTS bouquets_price_check;

-- VARCHAR(1000) already limits orders.description. bouquets.description is TEXT
-- and still needs its separate length check from V6.
ALTER TABLE orders DROP CONSTRAINT IF EXISTS orders_description_length;
