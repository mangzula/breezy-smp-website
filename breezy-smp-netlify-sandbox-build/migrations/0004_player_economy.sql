CREATE TABLE IF NOT EXISTS breezy_player_economy (
  minecraft_uuid TEXT PRIMARY KEY,
  username TEXT NOT NULL,
  money TEXT NOT NULL,
  mangcoins INTEGER NOT NULL CHECK (mangcoins >= 0),
  updated_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_breezy_player_economy_username
  ON breezy_player_economy(username COLLATE NOCASE);
