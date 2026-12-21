import { json } from "../../_lib/community.js";
import { serverAuthorized } from "../../_lib/staff-auth.js";

export async function onRequestGet({ request, env }) {
  if (!await serverAuthorized(request, env)) return json({ error: "Unauthorized." }, 401);
  if (!env.BREEZY_LINK_DB) return json({ error: "Staff database is unavailable." }, 503);
  try {
    const result = await env.BREEZY_LINK_DB.prepare(
      "SELECT report_id, resolution, closed_by_uuid, closed_at FROM breezy_staff_reports WHERE status='CLOSED' AND applied_at IS NULL ORDER BY closed_at LIMIT 50"
    ).all();
    return json({ decisions: result.results || [] });
  } catch (error) {
    console.error("Staff report decision poll failed", error);
    return json({ error: "Could not load report decisions." }, 503);
  }
}
