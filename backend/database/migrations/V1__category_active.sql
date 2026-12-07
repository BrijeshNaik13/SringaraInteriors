-- Apply once to an existing database before deploying the Phase 1 category entity.
ALTER TABLE categories
  ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT TRUE AFTER image_url;
