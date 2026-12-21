-- Run against the existing BREEZY_LINK_DB D1 database before enabling delivery.
CREATE TABLE IF NOT EXISTS breezy_store_deliveries (
  delivery_id TEXT PRIMARY KEY,
  capture_id TEXT NOT NULL,
  order_id TEXT NOT NULL,
  order_reference TEXT NOT NULL,
  minecraft_uuid TEXT NOT NULL,
  minecraft_username TEXT NOT NULL,
  product_id TEXT NOT NULL,
  quantity INTEGER NOT NULL CHECK (quantity BETWEEN 1 AND 10),
  status TEXT NOT NULL CHECK (status IN ('PENDING', 'PROCESSING', 'DELIVERED', 'NEEDS_MANUAL_REVIEW')),
  attempts INTEGER NOT NULL DEFAULT 0,
  lease_until INTEGER,
  created_at INTEGER NOT NULL,
  delivered_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_breezy_store_deliveries_pending
  ON breezy_store_deliveries(status, lease_until, created_at);
CREATE INDEX IF NOT EXISTS idx_breezy_store_deliveries_player
  ON breezy_store_deliveries(minecraft_uuid, status);
