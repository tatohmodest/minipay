-- Accounts hold a balance. USER accounts belong to customers; SETTLEMENT accounts are the
-- bank's side of deposits and withdrawals (money entering / leaving the system).
CREATE TABLE accounts (
    id          UUID          PRIMARY KEY,
    owner_name  VARCHAR(120)  NOT NULL,
    currency    VARCHAR(3)    NOT NULL,
    type        VARCHAR(20)   NOT NULL,
    balance     NUMERIC(19,2) NOT NULL,
    version     BIGINT        NOT NULL,
    created_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    -- Defence in depth: even if the Java check were bypassed, a customer balance can never go negative.
    CONSTRAINT chk_user_balance_non_negative CHECK (type = 'SETTLEMENT' OR balance >= 0)
);

-- One row per money movement (deposit, withdrawal, transfer).
CREATE TABLE transactions (
    id                UUID          PRIMARY KEY,
    type              VARCHAR(20)   NOT NULL,
    status            VARCHAR(20)   NOT NULL,
    debit_account_id  UUID          NOT NULL REFERENCES accounts(id),
    credit_account_id UUID          NOT NULL REFERENCES accounts(id),
    amount            NUMERIC(19,2) NOT NULL,
    currency          VARCHAR(3)    NOT NULL,
    idempotency_key   VARCHAR(100)  NOT NULL,
    request_hash      VARCHAR(64)   NOT NULL,
    reference         VARCHAR(140),
    created_at        TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT uq_transactions_idempotency_key UNIQUE (idempotency_key),
    CONSTRAINT chk_transaction_amount_positive CHECK (amount > 0)
);

-- Double-entry ledger: every transaction writes exactly one DEBIT and one CREDIT of the same amount,
-- so the sum of all debits always equals the sum of all credits. Rows are append-only.
CREATE TABLE ledger_entries (
    id              UUID          PRIMARY KEY,
    transaction_id  UUID          NOT NULL REFERENCES transactions(id),
    account_id      UUID          NOT NULL REFERENCES accounts(id),
    direction       VARCHAR(6)    NOT NULL,
    amount          NUMERIC(19,2) NOT NULL,
    balance_after   NUMERIC(19,2) NOT NULL,
    created_at      TIMESTAMP(6) WITH TIME ZONE NOT NULL,
    CONSTRAINT chk_entry_amount_positive CHECK (amount > 0)
);

CREATE INDEX idx_ledger_entries_account ON ledger_entries (account_id, created_at);
CREATE INDEX idx_ledger_entries_transaction ON ledger_entries (transaction_id);
