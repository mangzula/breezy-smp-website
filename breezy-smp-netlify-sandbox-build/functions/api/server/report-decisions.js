import { json } from "../../_lib/community.js";
import { serverAuthorized } from "../../_lib/staff-auth.js";

export async function onRequestGet({ request, env }) {
  if (!await serverAuthorized(request, env)) return json({ error: "Unauthorized." }, 401);
  if (!env.BREEZY_LINK_DB) return json({ error: "Staff database is unavailable." }, 503);
  try {
    const result = await env.BREEZY_LINK_DB.prepare(
      "SELECT report_id, status, assigned_to_uuid, assigned_to_username, closed_by_uuid, closed_at, resolution FROM breezy_staff_reports WHERE server_synced_status IS NULL OR server_synced_status != status ORDER BY report_id LIMIT 50"
    ).all();
    return json({ decisions: result.results || [] });
  } catch (error) {
    console.error("Staff report decision poll failed", error);
    return json({ error: "Could not load report decisions." }, 503);
  }
}
