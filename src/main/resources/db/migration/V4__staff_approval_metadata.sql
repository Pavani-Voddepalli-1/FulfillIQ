-- V4: Staff approval review metadata (non-destructive; nullable columns preserve all existing data).
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS business_unit VARCHAR(120);
ALTER TABLE app_users ADD COLUMN IF NOT EXISTS requested_warehouse_code VARCHAR(32);
