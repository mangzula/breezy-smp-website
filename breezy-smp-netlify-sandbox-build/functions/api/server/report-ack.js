import { json } from "../../_lib/community.js";
import { serverAuthorized } from "../../_lib/staff-auth.js";

export async function onRequestPost({ request, env }) {
  if (!await serverAuthorized(request, env)) return json({ error: "Unauthorized." }, 401);
  if (!env.BREEZY_LINK_DB) return json({ error: "Staff database is unavailable." }, 503);
  const body = await request.json().catch(() => null);
  const reportId = Number(body?.reportId);
  if (!Number.isInteger(reportId) || reportId < 1) return json({ error: "Invalid report ID." }, 400);
  try {
    const result = await env.BREEZY_LINK_DB.prepare(
      "UPDATE breezy_staff_reports SET applied_at=? WHERE report_id=? AND status='CLOSED' AND applied_at IS NULL"
    ).bind(Math.floor(Date.now() / 1000), reportId).run();
    if (result.meta?.changes) return json({ ok: true });
    const existing = await env.BREEZY_LINK_DB.prepare(
      "SELECT status, applied_at FROM breezy_staff_reports WHERE report_id=?"
    ).bind(reportId).first();
    if (existing?.status === "CLOSED" && existing.applied_at) return json({ ok: true });
    return json({ error: "Report is not awaiting application." }, 409);
  } catch (error) {
    console.error("Staff report acknowledgement failed", error);
    return json({ error: "Could not acknowledge report decision." }, 503);
  }
}
