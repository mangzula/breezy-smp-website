import { getPlayer, json } from "../../_lib/community.js";

const priorities = { OWNER: 100, CO_OWNER: 90, ADMIN: 80, MODERATOR: 60, HELPER: 40, MEMBER: 0 };

async function staffMember(request, env) {
  const me = await getPlayer(request, env).catch(() => null);
  if (!me) return null;
  const row = await env.BREEZY_LINK_DB.prepare(
    "SELECT role FROM breezy_staff_roles WHERE minecraft_uuid=?"
  ).bind(me.uuid.toLowerCase()).first();
  if (!row || priorities[row.role] < priorities.HELPER) return null;
  return { ...me, role: row.role };
}

export async function onRequestGet({ request, env }) {
  const staff = await staffMember(request, env);
  if (!staff) return json({ error: "Staff access required." }, 403);
  try {
    const result = await env.BREEZY_LINK_DB.prepare(
      "SELECT report_id, reporter_uuid, reporter_username, target_uuid, target_username, reason, status, created_at, evidence_json, resolution FROM breezy_staff_reports ORDER BY CASE status WHEN 'OPEN' THEN 0 ELSE 1 END, report_id DESC LIMIT 100"
    ).all();
    const reports = (result.results || []).map(row => ({
      ...row,
      evidence: (() => { try { return JSON.parse(row.evidence_json || "{}"); } catch { return {}; } })()
    }));
    return json({ staff: { username: staff.username, role: staff.role }, reports });
  } catch (error) {
    console.error("Staff reports list failed", error);
    return json({ error: "Could not load reports." }, 503);
  }
}

export async function onRequestPost({ request, env }) {
  const staff = await staffMember(request, env);
  if (!staff) return json({ error: "Staff access required." }, 403);
  const body = await request.json().catch(() => null);
  const reportId = Number(body?.reportId);
  const resolution = typeof body?.resolution === "string" ? body.resolution.trim().slice(0, 500) : "";
  if (!Number.isInteger(reportId) || reportId < 1 || !resolution) return json({ error: "Enter a report ID and resolution." }, 400);
  const now = Math.floor(Date.now() / 1000);
  try {
    const results = await env.BREEZY_LINK_DB.batch([
      env.BREEZY_LINK_DB.prepare(
        "UPDATE breezy_staff_reports SET status='CLOSED', closed_at=?, closed_by_uuid=?, resolution=? WHERE report_id=? AND status='OPEN'"
      ).bind(now, staff.uuid.toLowerCase(), resolution, reportId),
      env.BREEZY_LINK_DB.prepare(
        "INSERT INTO breezy_staff_web_audit (created_at, actor_uuid, actor_username, action, target, details) SELECT ?, ?, ?, 'REPORT_CLOSED', ?, ? WHERE changes() > 0"
      ).bind(now, staff.uuid.toLowerCase(), staff.username, String(reportId), resolution)
    ]);
    if (!results[0]?.meta?.changes) return json({ error: "That report is no longer open." }, 409);
    return json({ ok: true, reportId, status: "CLOSED" });
  } catch (error) {
    console.error("Staff report close failed", error);
    return json({ error: "Could not close this report." }, 503);
  }
}
