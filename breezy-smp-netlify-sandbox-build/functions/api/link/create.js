const json = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" } });

async function ensureSchema(db) {
  await db.prepare(`CREATE TABLE IF NOT EXISTS breezy_link_codes (
    code TEXT PRIMARY KEY,
    minecraft_uuid TEXT NOT NULL,
    minecraft_username TEXT NOT NULL,
    expires_at INTEGER NOT NULL,
    used INTEGER NOT NULL DEFAULT 0
  )`).run();
}

export async function onRequestPost({ request, env }) {
  if (!env.BREEZY_LINK_DB || !env.BREEZY_LINK_PLUGIN_TOKEN) return json({ error: "Link service is not configured." }, 503);
  const auth = request.headers.get("Authorization") || "";
  if (auth !== `Bearer ${env.BREEZY_LINK_PLUGIN_TOKEN}`) return json({ error: "Unauthorized." }, 401);
  let body;
  try { body = await request.json(); } catch { return json({ error: "Invalid JSON." }, 400); }
  const uuid = String(body.uuid || "").replace(/-/g, "").toLowerCase();
  const username = String(body.username || "");
  if (!/^[a-f0-9]{32}$/.test(uuid) || !/^[A-Za-z0-9_]{3,16}$/.test(username)) return json({ error: "Invalid Minecraft identity." }, 400);
  try {
    await ensureSchema(env.BREEZY_LINK_DB);
    const alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    const random = crypto.getRandomValues(new Uint8Array(8));
    let code = "";
    for (let i = 0; i < 8; i++) code += alphabet[random[i] % alphabet.length];
    const expiresAt = Math.floor(Date.now() / 1000) + 300;
    await env.BREEZY_LINK_DB.prepare("INSERT INTO breezy_link_codes (code, minecraft_uuid, minecraft_username, expires_at, used) VALUES (?, ?, ?, ?, 0)")
      .bind(code, uuid, username, expiresAt).run();
    return json({ ok: true, code, expiresAt });
  } catch (error) {
    return json({ error: "Could not create a link code." }, 500);
  }
}
