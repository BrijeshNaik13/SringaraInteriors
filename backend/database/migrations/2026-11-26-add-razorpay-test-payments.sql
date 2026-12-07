-- Existing payments are retained and linked to their existing users through orders.
-- Run once against shringara_interiors_db before starting the updated backend.
USE shringara_interiors_db;

ALTER TABLE payments
  MODIFY COLUMN order_id BIGINT UNSIGNED NULL,
  MODIFY COLUMN payment_status VARCHAR(24) NOT NULL DEFAULT 'PENDING',
  ADD COLUMN user_id BIGINT UNSIGNED NULL AFTER order_id,
  ADD COLUMN razorpay_order_id VARCHAR(64) NULL AFTER provider_reference,
  ADD COLUMN razorpay_payment_id VARCHAR(64) NULL AFTER razorpay_order_id,
  ADD COLUMN currency CHAR(3) NOT NULL DEFAULT 'INR' AFTER razorpay_payment_id;

UPDATE payments p
JOIN orders o ON o.order_id = p.order_id
SET p.user_id = o.user_id
WHERE p.user_id IS NULL;

ALTER TABLE payments
  MODIFY COLUMN user_id BIGINT UNSIGNED NOT NULL,
  ADD CONSTRAINT fk_payments_user FOREIGN KEY (user_id) REFERENCES users (user_id)
    ON DELETE RESTRICT ON UPDATE RESTRICT,
  ADD CONSTRAINT uq_payments_razorpay_order_id UNIQUE (razorpay_order_id),
  ADD CONSTRAINT uq_payments_razorpay_payment_id UNIQUE (razorpay_payment_id),
  ADD INDEX idx_payments_user (user_id),
  DROP CHECK chk_payments_status,
  ADD CONSTRAINT chk_payments_status CHECK (payment_status IN (
    'CREATED', 'PENDING', 'SUCCESS', 'FAILED', 'CANCELLED',
    'AUTHORIZED', 'CAPTURED', 'REFUNDED', 'PARTIALLY_REFUNDED'
  ));
