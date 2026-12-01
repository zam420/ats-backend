ALTER TABLE rbac_user
    ADD COLUMN invitation_token_hash VARCHAR(64) NULL,
    ADD COLUMN invitation_expires_at DATETIME(6) NULL,
    ADD UNIQUE INDEX idx_user_invitation_token_hash (invitation_token_hash);
