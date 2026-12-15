export async function onRequestPost({ request, env }) {
  const cookie = request.headers.get("Cookie") || "";
  const token = cookie.match(/(?:^|;\s*)breezy_session=([a-f0-9]{64})(?:;|$)/)?.[1];
  if (token && env.BREEZY_LINK_DB) {
    const bytes = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(token));
    const hash = [...new Uint8Array(bytes)].map(b => b.toString(16).padStart(2, "0")).join("");
    await env.BREEZY_LINK_DB.prepare("DELETE FROM breezy_web_sessions WHERE token_hash = ?").bind(hash).run();
  }
  return new Response(JSON.stringify({ ok: true }), { headers: { "Content-Type": "application/json", "Cache-Control": "no-store", "Set-Cookie": "breezy_session=; Path=/; HttpOnly; Secure; SameSite=Lax; Max-Age=0" } });
}
