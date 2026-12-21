import { json } from "../../_shared/paypal.js";

async function authorized(request, env) {
  const expected = env.BREEZY_STORE_DELIVERY_TOKEN || "";
  const supplied = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "");
  if (!expected || !supplied) return false;
  const encoder = new TextEncoder();
  const [a, b] = await Promise.all([
    crypto.subtle.digest("SHA-256", encoder.encode(expected)),
    crypto.subtle.digest("SHA-256", encoder.encode(supplied))
  ]);
  const left = new Uint8Array(a), right = new Uint8Array(b);
  return left.length === right.length && left.every((value, index) => value === right[index]);
}

export async function onRequestGet({ request, env }) {
  if (!await authorized(request, env)) return json({ error: "Unauthorized." }, 401);
  if (!env.BREEZY_LINK_DB) return json({ error: "Delivery database is unavailable." }, 503);

  const requested = Number(new URL(request.url).searchParams.get("limit") || 20);
  const limit = Number.isInteger(requested) ? Math.max(1, Math.min(50, requested)) : 20;
  const now = Math.floor(Date.now() / 1000);
  const leaseUntil = now + 90;

  try {
    const result = await env.BREEZY_LINK_DB.prepare(
      "UPDATE breezy_store_deliveries SET status = 'PROCESSING', lease_until = ?, attempts = attempts + 1 WHERE delivery_id IN (SELECT delivery_id FROM breezy_store_deliveries WHERE status = 'PENDING' OR (status = 'PROCESSING' AND lease_until < ?) ORDER BY created_at LIMIT ?) RETURNING delivery_id, minecraft_uuid, minecraft_username, product_id, quantity, order_reference, attempts"
    ).bind(leaseUntil, now, limit).all();
    return json({ deliveries: result.results || [], leaseSeconds: 90 });
  } catch (error) {
    console.error("Store delivery poll failed", error);
    return json({ error: "Could not retrieve pending deliveries." }, 503);
  }
}
