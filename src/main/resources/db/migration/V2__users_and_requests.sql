-- People who sign in. Passwords and PINs are stored only as BCrypt hashes, never in plain text.
CREATE TABLE app_users (
    id                   UUID          PRIMARY KEY,
    full_name            VARCHAR(120)  NOT NULL,
    email                VARCHAR(254)  NOT NULL,
    phone                VARCHAR(20)   NOT NULL,
    password_hash        VARCHAR(100)  NOT NULL,
    pin_hash             VARCHAR(100)  NOT NULL,
    pin_failed_attempts  INT           NOT NULL,
    pin_locked_until     TIMESTAMP(6) WITH TIME ZONE,
    version              BIGINT        NOT NULL,
    created_at           TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_app_users_email UNIQUE (email),
    CONSTRAINT uq_app_users_phone UNIQUE (phone)
);

-- Each customer wallet belongs to one user (settlement accounts belong to nobody).
ALTER TABLE accounts ADD COLUMN owner_user_id UUID REFERENCES app_users(id);
CREATE INDEX idx_accounts_owner ON accounts (owner_user_id);

-- "Receive": a user asks another user for money. The payer pays or declines.
CREATE TABLE payment_requests (
    id                 UUID          PRIMARY KEY,
    requester_user_id  UUID          NOT NULL REFERENCES app_users(id),
    payer_user_id      UUID          NOT NULL REFERENCES app_users(id),
    amount             NUMERIC(19,2) NOT NULL,
    currency           VARCHAR(3)    NOT NULL,
    note               VARCHAR(140),
    status             VARCHAR(20)   NOT NULL,
    transaction_id     UUID          REFERENCES transactions(id),
    version            BIGINT        NOT NULL,
    created_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at         TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_request_amount_positive CHECK (amount > 0)
);

CREATE INDEX idx_payment_requests_payer ON payment_requests (payer_user_id, created_at);
CREATE INDEX idx_payment_requests_requester ON payment_requests (requester_user_id, created_at);
CREATE INDEX idx_transactions_debit ON transactions (debit_account_id);
CREATE INDEX idx_transactions_credit ON transactions (credit_account_id);
