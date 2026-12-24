-- Apply to BREEZY_LINK_DB before enabling Breezy+ recurring billing.
CREATE TABLE IF NOT EXISTS breezy_subscriptions (
  paypal_subscription_id TEXT PRIMARY KEY,
  minecraft_uuid TEXT NOT NULL,
  minecraft_username TEXT NOT NULL,
  plan TEXT NOT NULL CHECK (plan IN ('breezy-plus','breezy-plus-plus','breezy-plus-plus-plus')),
  status TEXT NOT NULL CHECK (status IN ('APPROVAL_PENDING','ACTIVE','SUSPENDED','CANCELLED','EXPIRED')),
  started_at INTEGER,
  expires_at INTEGER,
  next_billing_at INTEGER,
  cancel_at_period_end INTEGER NOT NULL DEFAULT 0,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_breezy_subscriptions_player
  ON breezy_subscriptions(minecraft_uuid, status, expires_at);
CREATE UNIQUE INDEX IF NOT EXISTS idx_breezy_subscriptions_one_active
  ON breezy_subscriptions(minecraft_uuid) WHERE status = 'ACTIVE';
CREATE TABLE IF NOT EXISTS breezy_subscription_events (
  event_id TEXT PRIMARY KEY,
  event_type TEXT NOT NULL,
  received_at INTEGER NOT NULL
);