import { getPlayer, json } from "../_lib/community.js";

const DAY = 86400;
const RESUBMIT_SECONDS = 7 * DAY;

export async function onRequestGet({ request, env }) {
  const me = await getPlayer(request, env).catch(() => null);
  if (!me) return json({ error: "Log in with your linked Minecraft account first." }, 401);
  const db = env.BREEZY_LINK_DB;
  const now = Math.floor(Date.now() / 1000);
  try {
    const ban = await db.prepare(
      "SELECT punishment_id, reason, issued_at, expires_at FROM breezy_staff_bans WHERE minecraft_uuid=? AND status='ACTIVE' AND (expires_at=0 OR expires_at>?) ORDER BY issued_at DESC LIMIT 1"
    ).bind(me.uuid.toLowerCase(), now).first();
    const appeals = await db.prepare(
      "SELECT id, punishment_id, reason, status, staff_note, submitted_at, reviewed_at FROM breezy_ban_appeals WHERE player_uuid=? ORDER BY submitted_at DESC LIMIT 20"
    ).bind(me.uuid.toLowerCase()).all();
    let canAppeal = Boolean(ban);
    let retryAt = null;
    if (ban) {
      const existing = await db.prepare(
        "SELECT status, reviewed_at FROM breezy_ban_appeals WHERE player_uuid=? AND punishment_id=? ORDER BY submitted_at DESC LIMIT 1"
      ).bind(me.uuid.toLowerCase(), ban.punishment_id).first();
      if (existing && (existing.status === "OPEN" || existing.status === "APPROVED")) canAppeal = false;
      if (existing && existing.status === "DENIED" && existing.reviewed_at) {
        retryAt = existing.reviewed_at + RESUBMIT_SECONDS;
        if (now < retryAt) canAppeal = false;
      }
    }
    return json({ player: me, activeBan: ban || null, appeals: appeals.results || [], canAppeal, retryAt });
  } catch (error) {
    console.error("Appeal status lookup failed", error);
    return json({ error: "Could not load your appeal information." }, 503);
  }
}

export async function onRequestPost({ request, env }) {
  const me = await getPlayer(request, env).catch(() => null);
  if (!me) return json({ error: "Log in with your linked Minecraft account first." }, 401);
  const body = await request.json().catch(() => null);
  const reason = typeof body?.reason === "string" ? body.reason.trim() : "";
  if (reason.length < 20 || reason.length > 1500) {
    return json({ error: "Explain your appeal in 20–1,500 characters." }, 400);
  }
  const db = env.BREEZY_LINK_DB;
  const now = Math.floor(Date.now() / 1000);
  try {
    const ban = await db.prepare(
      "SELECT punishment_id FROM breezy_staff_bans WHERE minecraft_uuid=? AND status='ACTIVE' AND (expires_at=0 OR expires_at>?) ORDER BY issued_at DESC LIMIT 1"
    ).bind(me.uuid.toLowerCase(), now).first();
    if (!ban) return json({ error: "No active appealable ban was found for this linked account." }, 409);
    const existing = await db.prepare(
      "SELECT status, reviewed_at FROM breezy_ban_appeals WHERE player_uuid=? AND punishment_id=? ORDER BY submitted_at DESC LIMIT 1"
    ).bind(me.uuid.toLowerCase(), ban.punishment_id).first();
    if (existing && (existing.status === "OPEN" || existing.status === "APPROVED")) {
      return json({ error: "An appeal for this ban is already being processed." }, 409);
    }
    if (existing && existing.status === "DENIED" && existing.reviewed_at && now < existing.reviewed_at + RESUBMIT_SECONDS) {
      return json({ error: "A denied appeal can be resubmitted after seven days.", retryAt: existing.reviewed_at + RESUBMIT_SECONDS }, 429);
    }
    const result = await db.prepare(
      "INSERT INTO breezy_ban_appeals (player_uuid, player_username, punishment_id, reason, status, submitted_at) VALUES (?, ?, ?, ?, 'OPEN', ?)"
    ).bind(me.uuid.toLowerCase(), me.username, ban.punishment_id, reason, now).run();
    return json({ ok: true, appealId: result.meta?.last_row_id || null });
  } catch (error) {
    if (String(error?.message || error).toLowerCase().includes("unique")) {
      return json({ error: "An appeal for this ban is already being processed." }, 409);
    }
    console.error("Appeal submission failed", error);
    return json({ error: "Could not submit your appeal." }, 503);
  }
}
