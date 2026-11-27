-- System accounts (one SETTLEMENT + one REVENUE per currency) created by the migration itself.
-- Why here and not in Java at startup: in Kubernetes several backend pods start at the same time.
-- Flyway holds a database lock while migrating, so this runs exactly once, whatever the number of pods.
-- Fixed UUIDs keep it portable between PostgreSQL and H2 (no database-specific UUID function).
INSERT INTO accounts (id, owner_name, currency, type, balance, version, created_at) VALUES
  ('00000000-0000-0000-0000-00000000a001', 'SETTLEMENT-XAF',   'XAF', 'SETTLEMENT', 0, 0, CURRENT_TIMESTAMP),
  ('00000000-0000-0000-0000-00000000a002', 'SETTLEMENT-USD',   'USD', 'SETTLEMENT', 0, 0, CURRENT_TIMESTAMP),
  ('00000000-0000-0000-0000-00000000a003', 'SETTLEMENT-EUR',   'EUR', 'SETTLEMENT', 0, 0, CURRENT_TIMESTAMP),
  ('00000000-0000-0000-0000-00000000b001', 'MiniPay fees XAF', 'XAF', 'REVENUE',    0, 0, CURRENT_TIMESTAMP),
  ('00000000-0000-0000-0000-00000000b002', 'MiniPay fees USD', 'USD', 'REVENUE',    0, 0, CURRENT_TIMESTAMP),
  ('00000000-0000-0000-0000-00000000b003', 'MiniPay fees EUR', 'EUR', 'REVENUE',    0, 0, CURRENT_TIMESTAMP);
