-- Adds order currency/delivery and the server-created item snapshot used after verified payment.
-- Run once against shringara_interiors_db.
USE shringara_interiors_db;

ALTER TABLE payments
  ADD COLUMN purchase_snapshot LONGTEXT NULL AFTER razorpay_payment_id;

ALTER TABLE orders
  ADD COLUMN currency CHAR(3) NOT NULL DEFAULT 'INR' AFTER total_amount,
  ADD COLUMN delivery_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00 AFTER currency,
  MODIFY COLUMN order_status VARCHAR(20) NOT NULL DEFAULT 'PLACED',
  DROP CHECK chk_orders_status,
  ADD CONSTRAINT chk_orders_status CHECK (order_status IN (
    'PLACED', 'PENDING', 'CONFIRMED', 'PROCESSING', 'SHIPPED', 'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED'
  ));
