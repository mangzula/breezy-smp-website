const json=(data,status=200)=>new Response(JSON.stringify(data),{status,headers:{"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store"}});
export async function getPlayer(request,env){
  if(!env.BREEZY_LINK_DB) return null;
  const cookie=request.headers.get("Cookie")||"";
  const token=cookie.match(/(?:^|;\s*)breezy_session=([a-f0-9]{64})(?:;|$)/)?.[1];
  if(!token) return null;
  const bytes=await crypto.subtle.digest("SHA-256",new TextEncoder().encode(token));
  const hash=[...new Uint8Array(bytes)].map(b=>b.toString(16).padStart(2,"0")).join("");
  const now=Math.floor(Date.now()/1000);
  const row=await env.BREEZY_LINK_DB.prepare("SELECT minecraft_uuid AS uuid,minecraft_username AS username FROM breezy_web_sessions WHERE token_hash=? AND expires_at>?").bind(hash,now).first();
  return row||null;
}
export async function ensureCommunity(db){
  await db.prepare("CREATE TABLE IF NOT EXISTS breezy_players (uuid TEXT PRIMARY KEY, username TEXT NOT NULL COLLATE NOCASE, updated_at INTEGER NOT NULL)").run();
  await db.prepare("CREATE UNIQUE INDEX IF NOT EXISTS breezy_players_username ON breezy_players(username COLLATE NOCASE)").run();
  await db.prepare("CREATE TABLE IF NOT EXISTS breezy_friend_requests (id INTEGER PRIMARY KEY AUTOINCREMENT, sender_uuid TEXT NOT NULL, receiver_uuid TEXT NOT NULL, created_at INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'pending', UNIQUE(sender_uuid,receiver_uuid))").run();
  await db.prepare("CREATE TABLE IF NOT EXISTS breezy_friends (player_uuid TEXT NOT NULL, friend_uuid TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY(player_uuid,friend_uuid))").run();
  await db.prepare("CREATE TABLE IF NOT EXISTS breezy_blocks (player_uuid TEXT NOT NULL, blocked_uuid TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY(player_uuid,blocked_uuid))").run();
  await db.prepare("CREATE TABLE IF NOT EXISTS breezy_chat_messages (id INTEGER PRIMARY KEY AUTOINCREMENT, player_uuid TEXT NOT NULL, username TEXT NOT NULL, message TEXT NOT NULL, created_at INTEGER NOT NULL)").run();
  await db.prepare("CREATE TABLE IF NOT EXISTS breezy_chat_reports (id INTEGER PRIMARY KEY AUTOINCREMENT, reporter_uuid TEXT NOT NULL, message_id INTEGER NOT NULL, reason TEXT NOT NULL, created_at INTEGER NOT NULL, status TEXT NOT NULL DEFAULT 'open')").run();
  await db.prepare("CREATE TABLE IF NOT EXISTS breezy_direct_messages (id INTEGER PRIMARY KEY AUTOINCREMENT, sender_uuid TEXT NOT NULL, receiver_uuid TEXT NOT NULL, message TEXT NOT NULL, created_at INTEGER NOT NULL, read_at INTEGER)").run();
  await db.prepare("CREATE INDEX IF NOT EXISTS breezy_dm_pair ON breezy_direct_messages(sender_uuid,receiver_uuid,id)").run();
}
export {json};
