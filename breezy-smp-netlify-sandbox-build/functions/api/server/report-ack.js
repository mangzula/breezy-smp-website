import { json } from "../../_lib/community.js";
import { serverAuthorized } from "../../_lib/staff-auth.js";

export async function onRequestPost({ request, env }) {
  if (!await serverAuthorized(request, env)) return json({ error: "Unauthorized." }, 401);
  if (!env.BREEZY_LINK_DB) return json({ error: "Staff database is unavailable." }, 503);
  const body = await request.json().catch(() => null);
  const reportId = Number(body?.reportId);
  const status = ["OPEN", "IN_PROGRESS", "CLOSED"].includes(body?.status) ? body.status : "";
  if (!Number.isInteger(reportId) || reportId < 1 || !status) return json({ error: "Invalid report acknowledgement." }, 400);
  try {
    const result = await env.BREEZY_LINK_DB.prepare(
      "UPDATE breezy_staff_reports SET server_synced_status=? WHERE report_id=? AND status=?"
    ).bind(status, reportId, status).run();
    if (result.meta?.changes) return json({ ok: true });
    const existing = await env.BREEZY_LINK_DB.prepare(
      "SELECT status, server_synced_status FROM breezy_staff_reports WHERE report_id=?"
    ).bind(reportId).first();
    if (existing?.status === status && existing?.server_synced_status === status) return json({ ok: true });
    return json({ error: "Report status changed before acknowledgement." }, 409);
  } catch (error) {
    console.error("Staff report acknowledgement failed", error);
    return json({ error: "Could not acknowledge report decision." }, 503);
  }
}
