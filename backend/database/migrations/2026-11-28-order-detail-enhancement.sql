-- Adds the intermediate delivery status used by the customer order timeline.
USE shringara_interiors_db;

ALTER TABLE orders
  DROP CHECK chk_orders_status,
  ADD CONSTRAINT chk_orders_status CHECK (order_status IN (
    'PLACED', 'PENDING', 'CONFIRMED', 'PROCESSING', 'SHIPPED',
    'OUT_FOR_DELIVERY', 'DELIVERED', 'CANCELLED'
  ));
