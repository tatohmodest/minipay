-- Real mobile-money movements through PayUnit (MTN Mobile Money, Orange Money).
-- One row per deposit (COLLECTION) or withdrawal/send-to-number (PAYOUT). The row is the saga's state:
-- money only reaches the ledger when PayUnit confirms a collection, and a payout that definitely failed
-- is refunded to the wallet.
CREATE TABLE momo_payments (
    id                     UUID          PRIMARY KEY,
    kind                   VARCHAR(12)   NOT NULL,
    status                 VARCHAR(12)   NOT NULL,
    user_id                UUID          NOT NULL REFERENCES app_users (id),
    account_id             UUID          NOT NULL REFERENCES accounts (id),
    amount                 NUMERIC(19,2) NOT NULL,
    fee                    NUMERIC(19,2) NOT NULL DEFAULT 0,
    currency               VARCHAR(3)    NOT NULL,
    channel                VARCHAR(20)   NOT NULL,
    phone                  VARCHAR(20)   NOT NULL,
    beneficiary_name       VARCHAR(80),
    -- Our id sent to PayUnit as transaction_id. PayUnit callbacks name it, so it is unique.
    reference              VARCHAR(40)   NOT NULL UNIQUE,
    -- PayUnit's pay_token for payouts (used to look up a payout's status).
    pay_token              VARCHAR(100),
    -- userId:clientKey, so a retried request never starts a second payment.
    idempotency_key        VARCHAR(140)  NOT NULL UNIQUE,
    transaction_id         UUID          REFERENCES transactions (id),
    refund_transaction_id  UUID          REFERENCES transactions (id),
    message                VARCHAR(300),
    created_at             TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    updated_at             TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_momo_amount_positive CHECK (amount > 0)
);

CREATE INDEX idx_momo_status_created ON momo_payments (status, created_at);
CREATE INDEX idx_momo_user_created ON momo_payments (user_id, created_at DESC);
CREATE INDEX idx_momo_pay_token ON momo_payments (pay_token);
