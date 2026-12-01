CREATE TABLE audit_events (id UUID PRIMARY KEY DEFAULT gen_random_uuid(), user_id UUID REFERENCES user_accounts(id) ON DELETE SET NULL,
 event_type VARCHAR(50) NOT NULL, entity_type VARCHAR(50) NOT NULL, entity_id UUID, description TEXT NOT NULL,
 correlation_id VARCHAR(100), created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP);
