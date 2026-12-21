import { getPlayer, json } from "../../_lib/community.js";

const priorities = { OWNER: 100, CO_OWNER: 90, ADMIN: 80, MODERATOR: 60, HELPER: 40, MEMBER: 0 };

async function staffMember(request, env) {
  const me = await getPlayer(request, env).catch(() => null);
  if (!me || !env.BREEZY_LINK_DB) return null;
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
      "SELECT report_id, reporter_uuid, reporter_username, target_uuid, target_username, reason, status, created_at, evidence_json, resolution, assigned_to_uuid, assigned_to_username, investigation_note FROM breezy_staff_reports ORDER BY CASE status WHEN 'OPEN' THEN 0 WHEN 'IN_PROGRESS' THEN 1 ELSE 2 END, report_id DESC LIMIT 100"
    ).all();
    const reports = (result.results || []).map(row => ({
      ...row,
      evidence: (() => { try { return JSON.parse(row.evidence_json || "{}"); } catch { return {}; } })()
    }));
    return json({ staff: { uuid: staff.uuid, username: staff.username, role: staff.role }, reports });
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
  const action = typeof body?.action === "string" ? body.action : "";
  const note = typeof body?.note === "string" ? body.note.trim().slice(0, 1000) : "";
  const resolution = typeof body?.resolution === "string" ? body.resolution.trim().slice(0, 500) : "";
  if (!Number.isInteger(reportId) || reportId < 1 || !["ASSIGN", "INVESTIGATE", "CLOSE"].includes(action)) {
    return json({ error: "Invalid report action." }, 400);
  }

  const now = Math.floor(Date.now() / 1000);
  let updateStatement;
  let auditAction;
  let auditDetails;
  if (action === "ASSIGN") {
    updateStatement = env.BREEZY_LINK_DB.prepare(
      "UPDATE breezy_staff_reports SET status='IN_PROGRESS', assigned_to_uuid=?, assigned_to_username=? WHERE report_id=? AND status='OPEN'"
    ).bind(staff.uuid.toLowerCase(), staff.username, reportId);
    auditAction = "REPORT_ASSIGNED";
    auditDetails = "Assigned to " + staff.username;
  } else if (action === "INVESTIGATE") {
    if (note.length < 5) return json({ error: "Add an investigation note (at least 5 characters)." }, 400);
    updateStatement = env.BREEZY_LINK_DB.prepare(
      "UPDATE breezy_staff_reports SET investigation_note=substr(COALESCE(investigation_note, '') || char(10) || ?, -4000) WHERE report_id=? AND status='IN_PROGRESS' AND assigned_to_uuid=?"
    ).bind("[" + new Date(now * 1000).toISOString() + "] " + staff.username + ": " + note, reportId, staff.uuid.toLowerCase());
    auditAction = "REPORT_INVESTIGATION_NOTE";
    auditDetails = note;
  } else {
    if (resolution.length < 5) return json({ error: "Enter a resolution (at least 5 characters)." }, 400);
    updateStatement = env.BREEZY_LINK_DB.prepare(
      "UPDATE breezy_staff_reports SET status='CLOSED', closed_at=?, closed_by_uuid=?, resolution=? WHERE report_id=? AND status='IN_PROGRESS' AND assigned_to_uuid=?"
    ).bind(now, staff.uuid.toLowerCase(), resolution, reportId, staff.uuid.toLowerCase());
    auditAction = "REPORT_CLOSED";
    auditDetails = resolution;
  }

  try {
    const results = await env.BREEZY_LINK_DB.batch([
      updateStatement,
      env.BREEZY_LINK_DB.prepare(
        "INSERT INTO breezy_staff_web_audit (created_at, actor_uuid, actor_username, action, target, details) SELECT ?, ?, ?, ?, ?, ? WHERE changes() > 0"
      ).bind(now, staff.uuid.toLowerCase(), staff.username, auditAction, String(reportId), auditDetails)
    ]);
    if (!results[0]?.meta?.changes) {
      return json({ error: "That report is not available for this action. Check its status and assignment." }, 409);
    }
    return json({ ok: true, reportId, action });
  } catch (error) {
    console.error("Staff report workflow update failed", error);
    return json({ error: "Could not update this report." }, 503);
  }
}
