-- Fees: each deposit/withdrawal records the fee it charged; the fee itself is its own FEE transaction
-- (user -> REVENUE account) linked back to the payment it belongs to.
ALTER TABLE transactions ADD COLUMN fee NUMERIC(19,2) DEFAULT 0 NOT NULL;
ALTER TABLE transactions ADD COLUMN related_transaction_id UUID REFERENCES transactions(id);

-- Users: must confirm their email with a one-time code before they can sign in;
-- role USER or ADMIN; an admin can freeze an account (no money in or out).
ALTER TABLE app_users ADD COLUMN email_verified BOOLEAN DEFAULT FALSE NOT NULL;
ALTER TABLE app_users ADD COLUMN role VARCHAR(20) DEFAULT 'USER' NOT NULL;
ALTER TABLE app_users ADD COLUMN frozen BOOLEAN DEFAULT FALSE NOT NULL;

-- One pending email code per user. Only a hash of the code is stored.
CREATE TABLE email_verifications (
    user_id       UUID          PRIMARY KEY REFERENCES app_users(id),
    code_hash     VARCHAR(100)  NOT NULL,
    expires_at    TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    attempts      INT           NOT NULL,
    last_sent_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_transactions_created ON transactions (created_at);
CREATE INDEX idx_transactions_type ON transactions (type);
