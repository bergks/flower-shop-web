CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX customers_name_search_idx ON customers USING gin (lower(full_name) gin_trgm_ops);
CREATE INDEX bouquets_name_search_idx ON bouquets USING gin (lower(name) gin_trgm_ops);
CREATE INDEX orders_number_search_idx ON orders USING gin (lower(order_number) gin_trgm_ops);
CREATE INDEX orders_description_search_idx ON orders USING gin (lower(description) gin_trgm_ops);
CREATE INDEX user_accounts_name_search_idx ON user_accounts USING gin (lower(full_name) gin_trgm_ops);
CREATE INDEX user_accounts_email_search_idx ON user_accounts USING gin (lower(email) gin_trgm_ops);
CREATE INDEX audit_events_description_search_idx ON audit_events USING gin (lower(description) gin_trgm_ops);
