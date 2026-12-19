ALTER TABLE messages ADD COLUMN deleted_at timestamptz;
CREATE TABLE message_deletions (
    message_id bigint REFERENCES messages ON DELETE CASCADE,
    user_id bigint REFERENCES users ON DELETE CASCADE,
    PRIMARY KEY (message_id, user_id)
);

-- Keep one visibility rule for history, previews, unread counts and downloads.
CREATE VIEW visible_messages AS
SELECT m.*, p.user_id AS viewer_id
FROM messages m JOIN conversation_participants p ON p.conversation_id = m.conversation_id
WHERE NOT EXISTS (SELECT 1 FROM message_deletions d
                  WHERE d.message_id = m.id AND d.user_id = p.user_id);
