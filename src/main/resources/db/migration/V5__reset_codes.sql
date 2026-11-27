-- One-time codes for "forgot password" and "forgot PIN". One pending code per user per purpose.
CREATE TABLE reset_codes (
    id            UUID          PRIMARY KEY,
    user_id       UUID          NOT NULL REFERENCES app_users(id),
    purpose       VARCHAR(20)   NOT NULL,
    code_hash     VARCHAR(100)  NOT NULL,
    expires_at    TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    attempts      INT           NOT NULL,
    last_sent_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_reset_codes_user_purpose UNIQUE (user_id, purpose)
);
