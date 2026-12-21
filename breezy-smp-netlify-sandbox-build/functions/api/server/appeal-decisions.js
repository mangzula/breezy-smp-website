import { json } from "../../_lib/community.js";

function authorized(request, env) {
  const expected = env.BREEZY_STAFF_SYNC_TOKEN || "";
  const supplied = (request.headers.get("Authorization") || "").replace(/^Bearer\\s+/i, "");
  return Boolean(expected && supplied && expected === supplied);
}

export async function onRequestGet({ request, env }) {
  if (!authorized(request, env)) return json({ error: "Unauthorized." }, 401);
  if (!env.BREEZY_LINK_DB) return json({ error: "Staff database is unavailable." }, 503);
  try {
    const result = await env.BREEZY_LINK_DB.prepare(
      "SELECT id, punishment_id, player_uuid, player_username FROM breezy_ban_appeals WHERE status='APPROVED' ORDER BY reviewed_at LIMIT 50"
    ).all();
    return json({ decisions: result.results || [] });
  } catch (error) {
    console.error("Appeal decision poll failed", error);
    return json({ error: "Could not load appeal decisions." }, 503);
  }
}
