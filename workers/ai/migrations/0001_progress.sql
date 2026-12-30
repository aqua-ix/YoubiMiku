CREATE TABLE IF NOT EXISTS daily (
  player TEXT PRIMARY KEY, day TEXT NOT NULL, chats INTEGER NOT NULL DEFAULT 0,
  touches INTEGER NOT NULL DEFAULT 0
);
CREATE TABLE IF NOT EXISTS affinity (
  player TEXT NOT NULL, singer TEXT NOT NULL, points INTEGER NOT NULL,
  day TEXT NOT NULL, replies INTEGER NOT NULL, PRIMARY KEY(player,singer)
);
CREATE TABLE IF NOT EXISTS rewarded (
  event TEXT PRIMARY KEY, player TEXT NOT NULL, day TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS rewarded_by_player ON rewarded(player,day);
CREATE TABLE IF NOT EXISTS goals (
  player TEXT NOT NULL, singer TEXT NOT NULL, day TEXT NOT NULL,
  started INTEGER NOT NULL DEFAULT 0, action INTEGER NOT NULL DEFAULT 0,
  timer INTEGER NOT NULL DEFAULT 0, all_done INTEGER NOT NULL DEFAULT 0,
  bonus INTEGER NOT NULL DEFAULT 0,
  PRIMARY KEY(player,singer)
);
CREATE TABLE IF NOT EXISTS reports (
  id INTEGER PRIMARY KEY, player TEXT NOT NULL, singer TEXT NOT NULL,
  reply TEXT NOT NULL, reason TEXT NOT NULL, created_at INTEGER NOT NULL,
  reviewed_at INTEGER, detail TEXT, UNIQUE(player,singer,reply)
);
CREATE INDEX IF NOT EXISTS reports_queue ON reports(reviewed_at,created_at);
