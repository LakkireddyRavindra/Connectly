ALTER TABLE conversation_participants
    ADD COLUMN cleared_through bigint NOT NULL DEFAULT 0,
    ADD COLUMN hidden_at timestamptz;

-- Only a new, successfully inserted message restores a hidden chat.
CREATE FUNCTION restore_chat() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE conversation_participants SET hidden_at = NULL
    WHERE conversation_id = NEW.conversation_id AND hidden_at IS NOT NULL;
    RETURN NEW;
END;
$$;
CREATE TRIGGER restore_chat_after_send AFTER INSERT ON messages
FOR EACH ROW EXECUTE FUNCTION restore_chat();

CREATE OR REPLACE VIEW visible_messages AS
SELECT m.*, p.user_id AS viewer_id
FROM messages m JOIN conversation_participants p ON p.conversation_id = m.conversation_id
WHERE m.id > p.cleared_through AND NOT EXISTS (SELECT 1 FROM message_deletions d
                  WHERE d.message_id = m.id AND d.user_id = p.user_id);
