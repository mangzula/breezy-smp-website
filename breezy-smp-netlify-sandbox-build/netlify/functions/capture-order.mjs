import { IS_SANDBOX, json, orderStore, paypalRequest, paypalToken } from "./_paypal.mjs";

function verifiedCapture(order, record) {
  const unit = order?.purchase_units?.[0];
  const capture = unit?.payments?.captures?.find(item => item.status === "COMPLETED");
  if (!capture || unit?.custom_id !== record.reference) return null;
  if (capture.amount?.currency_code !== record.currency || capture.amount?.value !== record.total) return null;
  const expectedMerchant = process.env.PAYPAL_MERCHANT_ID;
  if (expectedMerchant && unit.payee?.merchant_id !== expectedMerchant) return null;
  return capture;
}

export default async function handler(request) {
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  if (!IS_SANDBOX) return json({ error: "This store build only supports Sandbox checkout." }, 403);
  const body = await request.json().catch(() => null);
  const orderId = typeof body?.orderID === "string" ? body.orderID : "";
  if (!/^[A-Z0-9-]{8,64}$/i.test(orderId)) return json({ error: "Invalid PayPal order ID." }, 400);

  const store = orderStore();
  const key = `orders/${orderId}`;
  const record = await store.get(key, { type: "json", consistency: "strong" });
  if (!record) return json({ error: "This order was not created by the Breezy SMP store." }, 404);
  if (record.status === "COMPLETED") return json({ ok: true, status: "COMPLETED", message: "This Sandbox order was already recorded." });

  try {
    const token = await paypalToken();
    // PayPal's stable request ID makes capture retries idempotent; no stale Blobs lock can block a valid order.
    const result = await paypalRequest(`/v2/checkout/orders/${encodeURIComponent(orderId)}/capture`, token, {
      method: "POST",
      headers: {
        "PayPal-Request-Id": `breezy-capture-${orderId}`,
        "Prefer": "return=representation"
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
    let capture = verifiedCapture(order, record);
    // Some PayPal capture responses omit expanded payment details. Fetch the order
    // directly before rejecting it, then apply the same strict verification.
    if (order.status !== "COMPLETED" || !capture) {
      const lookup = await paypalRequest(`/v2/checkout/orders/${encodeURIComponent(orderId)}`, token, { method: "GET" });
      if (lookup.response.ok) {
        order = lookup.data;
        capture = verifiedCapture(order, record);
      }
    }
    if (order.status !== "COMPLETED" || !capture) return json({ error: "PayPal did not return a verified completed payment for this exact order." }, 409);
    const updated = {
      ...record, status: "COMPLETED", captureId: capture.id,
      payerId: order.payer?.payer_id || null, completedAt: new Date().toISOString(), deliveryStatus: "NOT_CONNECTED"
    };
    await store.setJSON(key, updated);
    return json({ ok: true, status: "COMPLETED", orderReference: record.reference, message: "Sandbox payment verified and recorded. Minecraft delivery is not connected yet." });
  } catch (error) {
    console.error("Capture order error", error);
    return json({ error: "The secure Sandbox payment verification service failed. Contact store support before retrying." }, 500);
  }
}
