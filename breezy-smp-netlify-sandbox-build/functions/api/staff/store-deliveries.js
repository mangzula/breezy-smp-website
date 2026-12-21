import { getPlayer, json } from "../../_lib/community.js";

const priorities = { OWNER: 100, CO_OWNER: 90, ADMIN: 80, MODERATOR: 60, HELPER: 40, MEMBER: 0 };

async function staffMember(request, env) {
  const me = await getPlayer(request, env).catch(() => null);
  if (!me || !env.BREEZY_LINK_DB) return null;
  const row = await env.BREEZY_LINK_DB.prepare(
    "SELECT role FROM breezy_staff_roles WHERE minecraft_uuid=?"
  ).bind(me.uuid.toLowerCase()).first();
  if (!row || priorities[row.role] < priorities.ADMIN) return null;
  return { ...me, role: row.role };
}

export async function onRequestGet({ request, env }) {
  const staff = await staffMember(request, env);
  if (!staff) return json({ error: "Admin staff access required." }, 403);
  try {
    const result = await env.BREEZY_LINK_DB.prepare(
      "SELECT delivery_id, minecraft_username, product_id, quantity, order_reference, created_at, attempts FROM breezy_store_deliveries WHERE status='NEEDS_MANUAL_REVIEW' ORDER BY created_at ASC LIMIT 100"
    ).all();
    return json({ staff: { username: staff.username, role: staff.role }, deliveries: result.results || [] });
  } catch (error) {
    console.error("Manual store review lookup failed", error);
    return json({ error: "Could not load store reviews." }, 503);
  }
}

export async function onRequestPost({ request, env }) {
  const staff = await staffMember(request, env);
  if (!staff) return json({ error: "Admin staff access required." }, 403);
  const body = await request.json().catch(() => null);
  const deliveryId = typeof body?.deliveryId === "string" ? body.deliveryId : "";
  const note = typeof body?.note === "string" ? body.note.trim().slice(0, 500) : "";
  if (!/^[A-Za-z0-9:_-]{8,180}$/.test(deliveryId) || !note) {
    return json({ error: "Enter a valid delivery and confirm how it was fulfilled." }, 400);
  }
  const now = Math.floor(Date.now() / 1000);
  try {
    const results = await env.BREEZY_LINK_DB.batch([
      env.BREEZY_LINK_DB.prepare(
        "UPDATE breezy_store_deliveries SET status='DELIVERED', delivered_at=?, lease_until=NULL WHERE delivery_id=? AND status='NEEDS_MANUAL_REVIEW'"
      ).bind(now, deliveryId),
      env.BREEZY_LINK_DB.prepare(
        "INSERT INTO breezy_staff_web_audit (created_at, actor_uuid, actor_username, action, target, details) SELECT ?, ?, ?, 'STORE_DELIVERY_MARKED', ?, ? WHERE changes() > 0"
      ).bind(now, staff.uuid.toLowerCase(), staff.username, deliveryId, note)
    ]);
    if (!results[0]?.meta?.changes) return json({ error: "That delivery is no longer awaiting manual review." }, 409);
    return json({ ok: true, deliveryId, status: "DELIVERED" });
  } catch (error) {
    console.error("Manual store review update failed", error);
    return json({ error: "Could not update the store delivery." }, 503);
  }
}
