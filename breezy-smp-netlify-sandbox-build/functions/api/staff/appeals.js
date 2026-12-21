import { getPlayer, json } from "../../_lib/community.js";

const priorities = { OWNER: 100, CO_OWNER: 90, ADMIN: 80, MODERATOR: 60, HELPER: 40, MEMBER: 0 };

async function staffMember(request, env) {
  const me = await getPlayer(request, env).catch(() => null);
  if (!me) return null;
  const row = await env.BREEZY_LINK_DB.prepare(
    "SELECT role FROM breezy_staff_roles WHERE minecraft_uuid=?"
  ).bind(me.uuid.toLowerCase()).first();
  if (!row || priorities[row.role] < priorities.ADMIN) return null;
  return { ...me, role: row.role };
}

export async function onRequestGet({ request, env }) {
  const staff = await staffMember(request, env);
  if (!staff) return json({ error: "Staff access required." }, 403);
  try {
    const result = await env.BREEZY_LINK_DB.prepare(
      "SELECT a.id, a.player_uuid, a.player_username, a.punishment_id, a.reason, a.status, a.staff_note, a.submitted_at, a.reviewed_at, b.reason AS ban_reason, b.issued_at, b.expires_at FROM breezy_ban_appeals a LEFT JOIN breezy_staff_bans b ON b.punishment_id=a.punishment_id ORDER BY CASE a.status WHEN 'OPEN' THEN 0 WHEN 'APPROVED' THEN 1 ELSE 2 END, a.submitted_at DESC LIMIT 100"
    ).all();
    return json({ staff: { username: staff.username, role: staff.role }, appeals: result.results || [] });
  } catch (error) {
    console.error("Staff appeals list failed", error);
    return json({ error: "Could not load appeals." }, 503);
  }
}

export async function onRequestPost({ request, env }) {
  const staff = await staffMember(request, env);
  if (!staff) return json({ error: "Staff access required." }, 403);
  const body = await request.json().catch(() => null);
  const appealId = Number(body?.appealId);
  const decision = body?.decision === "APPROVED" || body?.decision === "DENIED" ? body.decision : "";
  const note = typeof body?.note === "string" ? body.note.trim().slice(0, 500) : "";
  if (!Number.isInteger(appealId) || appealId < 1 || !decision) return json({ error: "Invalid appeal decision." }, 400);
  const now = Math.floor(Date.now() / 1000);
  try {
    const appeal = await env.BREEZY_LINK_DB.prepare(
      "SELECT player_uuid FROM breezy_ban_appeals WHERE id=? AND status='OPEN'"
    ).bind(appealId).first();
    if (!appeal) return json({ error: "That appeal is no longer open." }, 409);
    if (appeal.player_uuid === staff.uuid.toLowerCase()) return json({ error: "You cannot review your own appeal." }, 403);
    const results = await env.BREEZY_LINK_DB.batch([
      env.BREEZY_LINK_DB.prepare(
        "UPDATE breezy_ban_appeals SET status=?, staff_note=?, reviewed_at=?, reviewed_by_uuid=?, reviewed_by_username=? WHERE id=? AND status='OPEN'"
      ).bind(decision, note, now, staff.uuid.toLowerCase(), staff.username, appealId),
      env.BREEZY_LINK_DB.prepare(
        "INSERT INTO breezy_staff_web_audit (created_at, actor_uuid, actor_username, action, target, details) SELECT ?, ?, ?, ?, ?, ? WHERE changes() > 0"
      ).bind(now, staff.uuid.toLowerCase(), staff.username, "APPEAL_" + decision, String(appealId), note)
    ]);
    if (!results[0]?.meta?.changes) return json({ error: "That appeal is no longer open." }, 409);
    return json({ ok: true, appealId, status: decision });
  } catch (error) {
    console.error("Staff appeal review failed", error);
    return json({ error: "Could not update this appeal." }, 503);
  }
}
