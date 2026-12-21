import { json } from "../../_lib/community.js";
import { serverAuthorized } from "../../_lib/staff-auth.js";


export async function onRequestGet({ request, env }) {
  if (!await serverAuthorized(request, env)) return json({ error: "Unauthorized." }, 401);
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
