CREATE TABLE order_notes (id UUID PRIMARY KEY DEFAULT gen_random_uuid(), order_id UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
 author_id UUID NOT NULL REFERENCES user_accounts(id) ON DELETE RESTRICT, content TEXT NOT NULL, pinned BOOLEAN NOT NULL DEFAULT FALSE,
 created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP, updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
 CONSTRAINT order_notes_content_check CHECK(length(trim(content)) > 0));
CREATE TABLE order_tags (order_id UUID NOT NULL REFERENCES orders(id) ON DELETE CASCADE,
 tag VARCHAR(50) NOT NULL, PRIMARY KEY(order_id, tag), CONSTRAINT order_tags_not_blank CHECK(length(trim(tag)) > 0));
