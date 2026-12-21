import { getPlayer, json } from "../../_lib/community.js";

const ownerRoles = new Set(["OWNER", "CO_OWNER"]);

export async function onRequestGet({ request, env }) {
  const me = await getPlayer(request, env).catch(() => null);
  if (!me) return json({ error: "Log in with your linked Minecraft account first." }, 401);
  try {
    const role = await env.BREEZY_LINK_DB.prepare(
      "SELECT role FROM breezy_staff_roles WHERE minecraft_uuid=?"
    ).bind(me.uuid.toLowerCase()).first();
    if (!role || !ownerRoles.has(role.role)) return json({ error: "Owner or Co-Owner access required." }, 403);
    const [plugin, web] = await Promise.all([
      env.BREEZY_LINK_DB.prepare(
        "SELECT entry_id AS id, created_at, actor, action, target, details FROM breezy_staff_audit ORDER BY entry_id DESC LIMIT 100"
      ).all(),
      env.BREEZY_LINK_DB.prepare(
        "SELECT id, created_at, actor_username AS actor, action, target, details FROM breezy_staff_web_audit ORDER BY created_at DESC LIMIT 100"
      ).all()
    ]);
    const entries = [
      ...(plugin.results || []).map(row => ({ ...row, source: "server" })),
      ...(web.results || []).map(row => ({ ...row, source: "website" }))
    ].sort((a, b) => {
      const stamp = value => typeof value === "number" ? value : Math.floor(Date.parse(value) / 1000) || 0;
      return stamp(b.created_at) - stamp(a.created_at);
    }).slice(0, 150);
    return json({ entries });
  } catch (error) {
    console.error("Staff audit lookup failed", error);
    return json({ error: "Could not load audit records." }, 503);
  }
}
