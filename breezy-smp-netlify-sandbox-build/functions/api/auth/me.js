const json = (data, status = 200) => new Response(JSON.stringify(data), { status, headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" } });
const hex = bytes => [...new Uint8Array(bytes)].map(b => b.toString(16).padStart(2, "0")).join("");
async function digest(value) { return hex(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value))); }
export async function onRequestGet({ request, env }) {
  if (!env.BREEZY_LINK_DB) return json({ loggedIn: false }, 503);
  const cookie = request.headers.get("Cookie") || "";
  const token = cookie.match(/(?:^|;\s*)breezy_session=([a-f0-9]{64})(?:;|$)/)?.[1];
  if (!token) return json({ loggedIn: false }, 401);
  try {
    const row = await env.BREEZY_LINK_DB.prepare("SELECT minecraft_uuid, minecraft_username, expires_at FROM breezy_web_sessions WHERE token_hash = ?")
      .bind(await digest(token)).first();
    if (!row || row.expires_at <= Math.floor(Date.now() / 1000)) return json({ loggedIn: false }, 401);
    return json({ loggedIn: true, username: row.minecraft_username, uuid: row.minecraft_uuid });
  } catch { return json({ loggedIn: false }, 503); }
}
