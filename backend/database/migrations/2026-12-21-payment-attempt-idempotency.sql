-- Adds a nullable, unique idempotency key for new checkout attempts.
-- Existing rows receive NULL and remain unchanged; MySQL/TiDB permit multiple NULLs
-- in a unique index. Apply only after backing up the target database.
ALTER TABLE payments
  ADD COLUMN idempotency_key VARCHAR(64) NULL,
  ADD UNIQUE INDEX uq_payments_idempotency_key (idempotency_key);

-- Post-migration verification (read-only):
-- SELECT COUNT(*) AS idempotency_keys FROM information_schema.columns
-- WHERE table_schema = DATABASE() AND table_name = 'payments' AND column_name = 'idempotency_key';
-- SHOW INDEX FROM payments WHERE Key_name = 'uq_payments_idempotency_key';
