import { json } from "../../_lib/community.js";

function authorized(request, env) {
  const expected = env.BREEZY_STAFF_SYNC_TOKEN || "";
  const supplied = (request.headers.get("Authorization") || "").replace(/^Bearer\\s+/i, "");
  return Boolean(expected && supplied && expected === supplied);
}

export async function onRequestPost({ request, env }) {
  if (!authorized(request, env)) return json({ error: "Unauthorized." }, 401);
  if (!env.BREEZY_LINK_DB) return json({ error: "Staff database is unavailable." }, 503);
  const body = await request.json().catch(() => null);
  const appealId = Number(body?.appealId);
  if (!Number.isInteger(appealId) || appealId < 1) return json({ error: "Invalid appeal ID." }, 400);
  try {
    const result = await env.BREEZY_LINK_DB.prepare(
      "UPDATE breezy_ban_appeals SET status='APPLIED', applied_at=? WHERE id=? AND status='APPROVED'"
    ).bind(Math.floor(Date.now() / 1000), appealId).run();
    if (!result.meta?.changes) {
      const existing = await env.BREEZY_LINK_DB.prepare("SELECT status FROM breezy_ban_appeals WHERE id=?").bind(appealId).first();
      if (existing?.status === "APPLIED") return json({ ok: true, status: "APPLIED" });
      return json({ error: "Appeal is not awaiting application." }, 409);
    }
    return json({ ok: true, status: "APPLIED" });
  } catch (error) {
    console.error("Appeal acknowledgement failed", error);
    return json({ error: "Could not acknowledge appeal." }, 503);
  }
}
