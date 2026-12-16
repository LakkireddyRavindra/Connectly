CREATE TABLE users (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username text NOT NULL,
    email text NOT NULL,
    password_hash text NOT NULL,
    display_name text NOT NULL,
    profile_image text,
    bio text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX users_username_ci ON users (lower(username));
CREATE UNIQUE INDEX users_email_ci ON users (lower(email));

CREATE TABLE chat_requests (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sender_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    receiver_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    status text NOT NULL DEFAULT 'PENDING'
        CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELLED')),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (sender_id <> receiver_id)
);
CREATE UNIQUE INDEX chat_requests_pending_pair ON chat_requests
    (least(sender_id, receiver_id), greatest(sender_id, receiver_id))
    WHERE status = 'PENDING';
CREATE INDEX chat_requests_outbox ON chat_requests (sender_id, status);
CREATE INDEX chat_requests_inbox ON chat_requests (receiver_id, status);

CREATE TABLE conversations (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    conversation_type text NOT NULL DEFAULT 'ONE_TO_ONE',
    user_low_id bigint NOT NULL REFERENCES users ON DELETE RESTRICT,
    user_high_id bigint NOT NULL REFERENCES users ON DELETE RESTRICT,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CHECK (user_low_id < user_high_id),
    UNIQUE (user_low_id, user_high_id)
);
CREATE INDEX conversations_high_user ON conversations (user_high_id);

CREATE TABLE conversation_participants (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    conversation_id bigint NOT NULL REFERENCES conversations ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES users ON DELETE RESTRICT,
    joined_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (conversation_id, user_id)
);
CREATE INDEX participants_user ON conversation_participants (user_id);

CREATE TABLE messages (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    conversation_id bigint NOT NULL REFERENCES conversations ON DELETE CASCADE,
    sender_id bigint NOT NULL REFERENCES users ON DELETE RESTRICT,
    client_message_id text NOT NULL,
    message_type text NOT NULL CHECK (message_type IN ('TEXT', 'IMAGE', 'VIDEO')),
    content text,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    UNIQUE (conversation_id, sender_id, client_message_id)
);
CREATE INDEX messages_history ON messages (conversation_id, id);
CREATE INDEX messages_sender ON messages (sender_id);

CREATE TABLE message_attachments (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    message_id bigint NOT NULL REFERENCES messages ON DELETE CASCADE,
    storage_key text NOT NULL,
    file_name text NOT NULL,
    mime_type text NOT NULL,
    file_size bigint NOT NULL CHECK (file_size >= 0),
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX attachments_message ON message_attachments (message_id);

CREATE TABLE message_receipts (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    message_id bigint NOT NULL REFERENCES messages ON DELETE CASCADE,
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    delivered_at timestamptz,
    read_at timestamptz,
    UNIQUE (message_id, user_id)
);
CREATE INDEX receipts_user ON message_receipts (user_id);

CREATE TABLE user_blocks (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    blocker_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    blocked_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    created_at timestamptz NOT NULL DEFAULT now(),
    CHECK (blocker_id <> blocked_id),
    UNIQUE (blocker_id, blocked_id)
);
CREATE INDEX blocks_target ON user_blocks (blocked_id);

CREATE TABLE refresh_tokens (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id bigint NOT NULL REFERENCES users ON DELETE CASCADE,
    token_hash text NOT NULL UNIQUE,
    expires_at timestamptz NOT NULL,
    revoked_at timestamptz,
    created_at timestamptz NOT NULL DEFAULT now()
);
CREATE INDEX refresh_tokens_user ON refresh_tokens (user_id);
