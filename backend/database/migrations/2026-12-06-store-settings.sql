CREATE TABLE store_settings (
  id INT NOT NULL PRIMARY KEY,
  store_name VARCHAR(160) NOT NULL,
  description VARCHAR(1000) NOT NULL,
  logo_url VARCHAR(2048) NULL,
  contact_email VARCHAR(254) NOT NULL,
  contact_phone VARCHAR(32) NOT NULL,
  store_address VARCHAR(1000) NOT NULL,
  currency CHAR(3) NOT NULL DEFAULT 'INR',
  tax_percent DECIMAL(5,2) NOT NULL DEFAULT 0.00,
  shipping_charge DECIMAL(12,2) NOT NULL DEFAULT 350.00,
  free_shipping_threshold DECIMAL(12,2) NOT NULL DEFAULT 5000.00,
  estimated_delivery_min_days INT NOT NULL DEFAULT 5,
  estimated_delivery_max_days INT NOT NULL DEFAULT 8,
  instagram_url VARCHAR(2048) NULL,
  facebook_url VARCHAR(2048) NULL,
  pinterest_url VARCHAR(2048) NULL,
  is_open BOOLEAN NOT NULL DEFAULT TRUE,
  updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
  CONSTRAINT chk_store_settings_id CHECK (id=1),
  CONSTRAINT chk_store_settings_shipping CHECK (shipping_charge>=0 AND free_shipping_threshold>=0),
  CONSTRAINT chk_store_settings_delivery CHECK (estimated_delivery_min_days>0 AND estimated_delivery_max_days>=estimated_delivery_min_days)
) ENGINE=InnoDB DEFAULT CHARACTER SET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;
INSERT INTO store_settings (id,store_name,description,contact_email,contact_phone,store_address) VALUES (1,'Shringara Interiors','','hello@shringara.example','','') ON DUPLICATE KEY UPDATE id=id;
