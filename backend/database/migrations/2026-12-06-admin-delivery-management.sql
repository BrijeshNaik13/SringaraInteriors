-- Delivery tracking fields and append-only status history for existing orders.
ALTER TABLE orders
  ADD COLUMN delivery_status VARCHAR(32) NOT NULL DEFAULT 'PROCESSING',
  ADD COLUMN tracking_number VARCHAR(100) NULL,
  ADD COLUMN courier_name VARCHAR(120) NULL,
  ADD COLUMN estimated_delivery_at TIMESTAMP(6) NULL;

UPDATE orders SET delivery_status = CASE order_status
  WHEN 'SHIPPED' THEN 'SHIPPED'
  WHEN 'OUT_FOR_DELIVERY' THEN 'OUT_FOR_DELIVERY'
  WHEN 'DELIVERED' THEN 'DELIVERED'
  WHEN 'CANCELLED' THEN 'DELIVERY_FAILED'
  ELSE 'PROCESSING' END;

CREATE TABLE delivery_history (
  delivery_history_id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
  order_id BIGINT UNSIGNED NOT NULL,
  delivery_status VARCHAR(32) NOT NULL,
  tracking_number VARCHAR(100) NULL,
  courier_name VARCHAR(120) NULL,
  created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
  PRIMARY KEY (delivery_history_id),
  CONSTRAINT fk_delivery_history_order FOREIGN KEY (order_id) REFERENCES orders(order_id) ON DELETE CASCADE,
  INDEX idx_delivery_history_order (order_id,created_at)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
