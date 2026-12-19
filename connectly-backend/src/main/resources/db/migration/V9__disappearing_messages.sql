ALTER TABLE conversations ADD COLUMN disappearing_seconds integer NOT NULL DEFAULT 0
    CHECK (disappearing_seconds IN (0, 86400));
ALTER TABLE messages ADD COLUMN expires_at timestamptz;
CREATE INDEX messages_due ON messages(expires_at) WHERE expires_at IS NOT NULL AND deleted_at IS NULL;

-- Snapshot the setting once, for both text and media. Editing never extends it.
CREATE FUNCTION assign_expiry() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    SELECT NEW.created_at + interval '24 hours' INTO NEW.expires_at
    FROM conversations WHERE id = NEW.conversation_id AND disappearing_seconds = 86400;
    RETURN NEW;
END;
$$;
CREATE TRIGGER assign_message_expiry BEFORE INSERT ON messages
FOR EACH ROW EXECUTE FUNCTION assign_expiry();

CREATE OR REPLACE VIEW visible_messages AS
SELECT m.id, m.conversation_id, m.sender_id, m.client_message_id, m.message_type,
       m.content, m.created_at, m.updated_at, m.edited_at, m.deleted_at,
       p.user_id AS viewer_id, m.expires_at
FROM messages m JOIN conversation_participants p ON p.conversation_id = m.conversation_id
WHERE (m.expires_at IS NULL OR m.expires_at > statement_timestamp())
  AND m.id > p.cleared_through AND NOT EXISTS (SELECT 1 FROM message_deletions d
                  WHERE d.message_id = m.id AND d.user_id = p.user_id);
