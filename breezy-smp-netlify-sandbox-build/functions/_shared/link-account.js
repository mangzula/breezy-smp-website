const hex = bytes => [...new Uint8Array(bytes)].map(b => b.toString(16).padStart(2, "0")).join("");
async function digest(value) {
  return hex(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value)));
}
export async function linkedMinecraftAccount(request, env) {
  if (!env.BREEZY_LINK_DB) return null;
  const cookie = request.headers.get("Cookie") || "";
  const token = cookie.match(/(?:^|;\\s*)breezy_session=([a-f0-9]{64})(?:;|$)/)?.[1];
  if (!token) return null;
  const row = await env.BREEZY_LINK_DB.prepare(
    "SELECT minecraft_uuid, minecraft_username, expires_at FROM breezy_web_sessions WHERE token_hash = ?"
  ).bind(await digest(token)).first();
  if (!row || row.expires_at <= Math.floor(Date.now() / 1000)) return null;
  const uuid = String(row.minecraft_uuid || "").replace(/-/g, "").toLowerCase();
  if (!/^[a-f0-9]{32}$/.test(uuid) || !/^[A-Za-z0-9_]{3,16}$/.test(row.minecraft_username || "")) return null;
  return { uuid, username: row.minecraft_username };
}
export function json(data, status = 200) {
  return Response.json(data, { status, headers: { "Cache-Control": "no-store" } });
}