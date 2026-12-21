import { json, paypalRequest, paypalStore, paypalToken, sandboxOnly } from "../../_shared/paypal.js";

function verifiedCapture(order, record, env) {
  const unit = order?.purchase_units?.[0];
  const capture = unit?.payments?.captures?.find(item => item.status === "COMPLETED");
  if (!capture || unit?.custom_id !== record.reference) return null;
  if (capture.amount?.currency_code !== record.currency || capture.amount?.value !== record.total) return null;
  if (env.PAYPAL_MERCHANT_ID && unit.payee?.merchant_id !== env.PAYPAL_MERCHANT_ID) return null;
  return capture;
}

export async function onRequestPost({ request, env }) {
  if (!sandboxOnly(env)) return json({ error: "This store build only supports Sandbox checkout." }, 403);

  const body = await request.json().catch(() => null);
  const orderId = typeof body?.orderID === "string" ? body.orderID : "";
  if (!/^[A-Z0-9-]{8,64}$/i.test(orderId)) return json({ error: "Invalid PayPal order ID." }, 400);

  try {
    const store = paypalStore(env);
    const key = `orders/${orderId}`;
    const record = await store.get(key, "json");
    if (!record) return json({ error: "This order was not created by the Breezy SMP store." }, 404);
    if (record.status === "COMPLETED" && record.deliveryStatus === "QUEUED") {
      return json({ ok: true, status: "COMPLETED", deliveryStatus: "QUEUED", message: "This Sandbox order was already verified and queued." });
    }

    const token = await paypalToken(env);
    const result = await paypalRequest(`/v2/checkout/orders/${encodeURIComponent(orderId)}/capture`, token, {
      method: "POST",
      headers: {
        "PayPal-Request-Id": `breezy-capture-${orderId}`,
        Prefer: "return=representation"
      },
      body: "{}"
    });

    let order = result.data;
    if (!result.response.ok) {
      const lookup = await paypalRequest(`/v2/checkout/orders/${encodeURIComponent(orderId)}`, token, { method: "GET" });
      if (!lookup.response.ok) {
        console.error("PayPal capture failed", result.data);
        return json({ error: "PayPal could not confirm this payment. No store delivery was triggered." }, 502);
      }
      order = lookup.data;
    }

    let capture = verifiedCapture(order, record, env);
    if (order.status !== "COMPLETED" || !capture) {
      const lookup = await paypalRequest(`/v2/checkout/orders/${encodeURIComponent(orderId)}`, token, { method: "GET" });
      if (lookup.response.ok) {
        order = lookup.data;
        capture = verifiedCapture(order, record, env);
      }
    }

    if (order.status !== "COMPLETED" || !capture) {
      return json({ error: "PayPal did not return a verified completed payment for this exact order." }, 409);
    }

    if (!env.BREEZY_LINK_DB) {
      return json({ error: "Payment was verified, but delivery storage is unavailable. Contact store support; do not pay again." }, 503);
    }

    const deliveries = record.items.map(item => ({
      deliveryId: `${capture.id}:${item.id}`,
      captureId: capture.id,
      orderId,
      orderReference: record.reference,
      minecraftUuid: record.minecraftUuid,
      minecraftUsername: record.username,
      productId: item.id,
      quantity: item.quantity
    }));

    // Stable delivery IDs make this safe to repeat if the KV write or HTTP response fails.
    await env.BREEZY_LINK_DB.batch(deliveries.map(item =>
      env.BREEZY_LINK_DB.prepare(
        "INSERT OR IGNORE INTO breezy_store_deliveries (delivery_id, capture_id, order_id, order_reference, minecraft_uuid, minecraft_username, product_id, quantity, status, created_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?)"
      ).bind(item.deliveryId, item.captureId, item.orderId, item.orderReference,
        item.minecraftUuid, item.minecraftUsername, item.productId, item.quantity, Math.floor(Date.now() / 1000))
    ));

    const updated = {
      ...record,
      status: "COMPLETED",
      captureId: capture.id,
      payerId: order.payer?.payer_id || null,
      completedAt: new Date().toISOString(),
      deliveryStatus: "QUEUED"
    };
    await store.put(key, JSON.stringify(updated));

    return json({
      ok: true,
      status: "COMPLETED",
      deliveryStatus: "QUEUED",
      orderReference: record.reference,
      message: "Sandbox payment verified and queued for server delivery."
    });
  } catch (error) {
    console.error("Capture order error", error);
    return json({ error: "The secure Sandbox payment verification service failed. Contact store support before retrying." }, 500);
  }
}
