ALTER TABLE refresh_tokens ADD COLUMN family_id uuid NOT NULL DEFAULT gen_random_uuid();
ALTER TABLE refresh_tokens ALTER COLUMN family_id DROP DEFAULT;
CREATE INDEX refresh_tokens_family ON refresh_tokens (family_id, id);
CREATE UNIQUE INDEX refresh_tokens_active_family ON refresh_tokens (family_id)
    WHERE revoked_at IS NULL;
