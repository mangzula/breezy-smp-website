CREATE TABLE IF NOT EXISTS breezy_staff_roles (
  minecraft_uuid TEXT PRIMARY KEY,
  username TEXT NOT NULL,
  role TEXT NOT NULL,
  updated_at INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS breezy_staff_bans (
  punishment_id TEXT PRIMARY KEY,
  minecraft_uuid TEXT NOT NULL,
  username TEXT NOT NULL,
  reason TEXT NOT NULL,
  actor_uuid TEXT,
  issued_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL DEFAULT 0,
  status TEXT NOT NULL DEFAULT 'ACTIVE'
);

CREATE INDEX IF NOT EXISTS idx_breezy_staff_bans_player
  ON breezy_staff_bans(minecraft_uuid, status, issued_at);

CREATE TABLE IF NOT EXISTS breezy_ban_appeals (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  player_uuid TEXT NOT NULL,
  player_username TEXT NOT NULL,
  punishment_id TEXT NOT NULL,
  reason TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'OPEN',
  staff_note TEXT,
  submitted_at INTEGER NOT NULL,
  reviewed_at INTEGER,
  reviewed_by_uuid TEXT,
  reviewed_by_username TEXT,
  applied_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_breezy_ban_appeals_player
  ON breezy_ban_appeals(player_uuid, punishment_id, submitted_at);

CREATE INDEX IF NOT EXISTS idx_breezy_ban_appeals_status
  ON breezy_ban_appeals(status, submitted_at);

CREATE TABLE IF NOT EXISTS breezy_staff_reports (
  report_id INTEGER PRIMARY KEY,
  reporter_uuid TEXT NOT NULL,
  reporter_username TEXT NOT NULL,
  target_uuid TEXT NOT NULL,
  target_username TEXT NOT NULL,
  reason TEXT NOT NULL,
  status TEXT NOT NULL DEFAULT 'OPEN',
  created_at TEXT NOT NULL,
  evidence_json TEXT NOT NULL DEFAULT '{}',
  closed_at INTEGER,
  closed_by_uuid TEXT,
  resolution TEXT,
  assigned_to_uuid TEXT,
  assigned_to_username TEXT,
  investigation_note TEXT,
  server_synced_status TEXT,
  applied_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_breezy_staff_reports_status
  ON breezy_staff_reports(status, report_id);

CREATE TABLE IF NOT EXISTS breezy_staff_audit (
  entry_id INTEGER PRIMARY KEY,
  created_at TEXT NOT NULL,
  actor TEXT NOT NULL,
  action TEXT NOT NULL,
  target TEXT NOT NULL,
  details TEXT NOT NULL
);

CREATE TABLE IF NOT EXISTS breezy_staff_web_audit (
  id INTEGER PRIMARY KEY AUTOINCREMENT,
  created_at INTEGER NOT NULL,
  actor_uuid TEXT NOT NULL,
  actor_username TEXT NOT NULL,
  action TEXT NOT NULL,
  target TEXT NOT NULL,
  details TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_breezy_staff_web_audit_created
  ON breezy_staff_web_audit(created_at DESC);

-- Prevent duplicate open or approved appeals for the same ban during concurrent submissions.
CREATE UNIQUE INDEX IF NOT EXISTS idx_breezy_ban_appeals_one_active
  ON breezy_ban_appeals(player_uuid, punishment_id)
  WHERE status IN ('OPEN', 'APPROVED');
