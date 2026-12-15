const json = (data, status = 200, headers = {}) => new Response(JSON.stringify(data), { status, headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store", ...headers } });
const hex = bytes => [...new Uint8Array(bytes)].map(b => b.toString(16).padStart(2, "0")).join("");
async function digest(value) { return hex(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value))); }
async function ensureSchema(db) {
  await db.prepare(`CREATE TABLE IF NOT EXISTS breezy_link_codes (
    code TEXT PRIMARY KEY, minecraft_uuid TEXT NOT NULL, minecraft_username TEXT NOT NULL,
    expires_at INTEGER NOT NULL, used INTEGER NOT NULL DEFAULT 0
  )`).run();
  await db.prepare(`CREATE TABLE IF NOT EXISTS breezy_web_sessions (
    token_hash TEXT PRIMARY KEY, minecraft_uuid TEXT NOT NULL, minecraft_username TEXT NOT NULL, expires_at INTEGER NOT NULL
  )`).run();
}
export async function onRequestPost({ request, env }) {
  if (!env.BREEZY_LINK_DB) return json({ error: "Login is not configured." }, 503);
  let body;
  try { body = await request.json(); } catch { return json({ error: "Invalid request." }, 400); }
  const code = String(body.code || "").trim().toUpperCase();
  if (!/^[A-HJ-NP-Z2-9]{8}$/.test(code)) return json({ error: "Enter the 8-character code shown in Minecraft." }, 400);
  try {
    const db = env.BREEZY_LINK_DB;
    await ensureSchema(db);
    const now = Math.floor(Date.now() / 1000);
    const claimed = await db.prepare("UPDATE breezy_link_codes SET used = 1 WHERE code = ? AND used = 0 AND expires_at > ? RETURNING minecraft_uuid, minecraft_username")
      .bind(code, now).first();
    if (!claimed) return json({ error: "That code is invalid, expired, or already used. Generate a new /link code in-game." }, 400);
    const tokenBytes = crypto.getRandomValues(new Uint8Array(32));
    const token = hex(tokenBytes);
    const expiresAt = now + 604800;
    await db.prepare("INSERT INTO breezy_web_sessions (token_hash, minecraft_uuid, minecraft_username, expires_at) VALUES (?, ?, ?, ?)")
      .bind(await digest(token), claimed.minecraft_uuid, claimed.minecraft_username, expiresAt).run();
    return json({ ok: true, username: claimed.minecraft_username }, 200, {
      "Set-Cookie": `breezy_session=${token}; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=604800`
    });
  } catch (error) {
    return json({ error: "Login could not be completed. Try again." }, 500);
  }
}
