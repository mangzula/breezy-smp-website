import { json } from "../../_lib/community.js";
import { serverAuthorized } from "../../_lib/staff-auth.js";

const uuidPattern = /^[a-f0-9]{8}-?[a-f0-9]{4}-?[a-f0-9]{4}-?[a-f0-9]{4}-?[a-f0-9]{12}$/i;
const text = (value, max = 1000) => typeof value === "string" ? value.slice(0, max) : "";

export async function onRequestPost({ request, env }) {
  if (!await serverAuthorized(request, env)) return json({ error: "Unauthorized." }, 401);
  if (!env.BREEZY_LINK_DB) return json({ error: "Staff database is unavailable." }, 503);
  const body = await request.json().catch(() => null);
  if (!body || typeof body !== "object") return json({ error: "Invalid sync payload." }, 400);

  if (![body.staff, body.bans, body.reports, body.audit].every(Array.isArray)) {
    return json({ error: "A complete staff sync snapshot is required." }, 400);
  }
  if (body.staff.length > 100 || body.bans.length > 500 || body.reports.length > 500 || body.audit.length > 10000) {
    return json({ error: "Staff sync snapshot exceeds the supported size." }, 413);
  }
  const staff = body.staff;
  const bans = body.bans;
  const reports = body.reports;
  const audit = body.audit.slice(-500);
  const db = env.BREEZY_LINK_DB;

  // Validate the complete role snapshot before touching the live permission table.
  // D1 batches are transactional, so a failed replacement cannot leave staff locked out.
  const roleRows = [];
  for (const item of staff) {
    const uuid = text(item?.uuid, 40);
    const username = text(item?.username, 16);
    if (!uuidPattern.test(uuid) || !/^[A-Za-z0-9_]{3,16}$/.test(username)
        || !["OWNER", "CO_OWNER", "ADMIN", "MODERATOR", "HELPER"].includes(item?.role)) {
      return json({ error: "Staff sync contains an invalid role entry; no roles were changed." }, 400);
    }
    roleRows.push([uuid.toLowerCase(), username, item.role, Math.floor(Date.now() / 1000)]);
  }
  const roleStatements = [db.prepare("DELETE FROM breezy_staff_roles")];
  if (roleRows.length) {
    const values = roleRows.map(() => "(?, ?, ?, ?)").join(", ");
    roleStatements.push(db.prepare(
      "INSERT INTO breezy_staff_roles (minecraft_uuid, username, role, updated_at) VALUES " + values
    ).bind(...roleRows.flat()));
  }

  const banStatements = [];
  const banIds = [];
  const statements = [];

  for (const item of bans) {
    const punishmentId = text(item?.punishmentId, 180);
    const banUuid = text(item?.uuid, 40);
    if (!punishmentId || !uuidPattern.test(banUuid)) {
      return json({ error: "Staff sync contains an invalid ban entry; no snapshot changes were applied." }, 400);
    }
    const status = ["ACTIVE", "REVOKED", "EXPIRED", "APPEAL_APPROVED"].includes(item.status) ? item.status : "ACTIVE";
    banIds.push(punishmentId);
    banStatements.push(db.prepare(
      "INSERT INTO breezy_staff_bans (punishment_id, minecraft_uuid, username, reason, actor_uuid, issued_at, expires_at, status) VALUES (?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT(punishment_id) DO UPDATE SET minecraft_uuid=excluded.minecraft_uuid, username=excluded.username, reason=excluded.reason, actor_uuid=excluded.actor_uuid, issued_at=excluded.issued_at, expires_at=excluded.expires_at, status=excluded.status"
    ).bind(punishmentId, banUuid.toLowerCase(), text(item.username, 16), text(item.reason, 500),
      text(item.actorUuid, 40), Number(item.issuedAt) || Math.floor(Date.now() / 1000),
      Math.max(0, Number(item.expiresAt) || 0), status));
  }

  for (const item of reports) {
    const id = Number(item?.id);
    if (!Number.isInteger(id) || id < 1 || !uuidPattern.test(text(item?.reporterUuid, 40)) || !uuidPattern.test(text(item?.targetUuid, 40))) continue;
    const status = item.status === "CLOSED" ? "CLOSED" : "OPEN";
    statements.push(db.prepare(
      "INSERT INTO breezy_staff_reports (report_id, reporter_uuid, reporter_username, target_uuid, target_username, reason, status, created_at, evidence_json, closed_at, closed_by_uuid, resolution) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?) ON CONFLICT(report_id) DO UPDATE SET reporter_uuid=excluded.reporter_uuid, reporter_username=excluded.reporter_username, target_uuid=excluded.target_uuid, target_username=excluded.target_username, reason=excluded.reason, created_at=excluded.created_at, evidence_json=excluded.evidence_json, status=CASE WHEN breezy_staff_reports.status IN ('OPEN','IN_PROGRESS') AND excluded.status='CLOSED' THEN 'CLOSED' ELSE breezy_staff_reports.status END, closed_at=COALESCE(excluded.closed_at,breezy_staff_reports.closed_at), closed_by_uuid=COALESCE(excluded.closed_by_uuid,breezy_staff_reports.closed_by_uuid), resolution=COALESCE(excluded.resolution,breezy_staff_reports.resolution)"
    ).bind(id, text(item.reporterUuid, 40).toLowerCase(), text(item.reporterUsername, 16),
      text(item.targetUuid, 40).toLowerCase(), text(item.targetUsername, 16), text(item.reason, 500),
      status, text(item.createdAt, 80), JSON.stringify(item.evidence && typeof item.evidence === "object" ? item.evidence : {}),
      Number(item.closedAt) || null, text(item.closedByUuid, 40) || null, text(item.resolution, 500) || null));
  }

  for (const item of audit) {
    const id = Number(item?.id);
    if (!Number.isInteger(id) || id < 1) continue;
    statements.push(db.prepare(
      "INSERT OR IGNORE INTO breezy_staff_audit (entry_id, created_at, actor, action, target, details) VALUES (?, ?, ?, ?, ?, ?)"
    ).bind(id, text(item.time, 80), text(item.actor, 64), text(item.action, 80), text(item.target, 64), text(item.details, 500)));
  }

  try {
    await db.batch(roleStatements);
    for (let i = 0; i < banStatements.length; i += 80) {
      await db.batch(banStatements.slice(i, i + 80));
    }
    // Only revoke stale records after every supplied ban has been upserted.
    // A failed chunk therefore cannot temporarily revoke the entire staff ban list.
    const staleBanUpdate = banIds.length
      ? db.prepare("UPDATE breezy_staff_bans SET status='REVOKED' WHERE punishment_id NOT IN (" + banIds.map(() => "?").join(",") + ")").bind(...banIds)
      : db.prepare("UPDATE breezy_staff_bans SET status='REVOKED'");
    await staleBanUpdate.run();
    for (let i = 0; i < statements.length; i += 80) {
      await db.batch(statements.slice(i, i + 80));
    }
    return json({ ok: true, staff: staff.length, bans: bans.length, reports: reports.length, audit: audit.length });
  } catch (error) {
    console.error("BreezyStaff sync failed", error);
    return json({ error: "Could not synchronize staff data." }, 503);
  }
}
