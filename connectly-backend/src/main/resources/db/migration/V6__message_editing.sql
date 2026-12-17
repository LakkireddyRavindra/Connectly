ALTER TABLE messages ADD COLUMN edited_at timestamptz;
ALTER TABLE conversation_participants ADD COLUMN history_version bigint NOT NULL DEFAULT 0;
