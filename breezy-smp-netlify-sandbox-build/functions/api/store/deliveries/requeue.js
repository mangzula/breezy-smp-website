import { json } from "../../../_shared/paypal.js";

async function authorized(request, env) {
  const expected = env.BREEZY_STORE_DELIVERY_TOKEN || "";
  const supplied = (request.headers.get("Authorization") || "").replace(/^Bearer\\s+/i, "");
  if (!expected || !supplied) return false;
  const encoder = new TextEncoder();
  const [a, b] = await Promise.all([
    crypto.subtle.digest("SHA-256", encoder.encode(expected)),
    crypto.subtle.digest("SHA-256", encoder.encode(supplied))
  ]);
  const left = new Uint8Array(a), right = new Uint8Array(b);
  return left.length === right.length && left.every((value, index) => value === right[index]);
}

export async function onRequestPost({ request, env }) {
  if (!await authorized(request, env)) return json({ error: "Unauthorized." }, 401);
  if (!env.BREEZY_LINK_DB) return json({ error: "Delivery database is unavailable." }, 503);
  const body = await request.json().catch(() => null);
  const deliveryId = typeof body?.deliveryId === "string" ? body.deliveryId : "";
  if (!/^[A-Za-z0-9:_-]{8,180}$/.test(deliveryId)) return json({ error: "Invalid delivery ID." }, 400);

  try {
    const update = await env.BREEZY_LINK_DB.prepare(
      "UPDATE breezy_store_deliveries SET status = 'PENDING', lease_until = NULL, delivered_at = NULL WHERE delivery_id = ? AND status = 'NEEDS_MANUAL_REVIEW'"
    ).bind(deliveryId).run();
    if (update.meta?.changes) return json({ ok: true, status: "PENDING" });

    const existing = await env.BREEZY_LINK_DB.prepare(
      "SELECT status FROM breezy_store_deliveries WHERE delivery_id = ?"
    ).bind(deliveryId).first();
    if (!existing) return json({ error: "Delivery not found." }, 404);
    return json({ error: "Only NEEDS_MANUAL_REVIEW deliveries can be requeued.", status: existing.status }, 409);
  } catch (error) {
    console.error("Store delivery requeue failed", error);
    return json({ error: "Could not requeue delivery." }, 503);
  }
}
