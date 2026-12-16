import { json, paypalRequest, paypalStore, paypalToken, sandboxOnly } from "../../_shared/paypal.js";
import { getPlayer } from "../../_lib/community.js";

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

  const player = await getPlayer(request, env);
  if (!player) return json({ error: "Sign in with your linked Minecraft account before confirming checkout." }, 401);

  const body = await request.json().catch(() => null);
  const orderId = typeof body?.orderID === "string" ? body.orderID : "";
  if (!/^[A-Z0-9-]{8,64}$/i.test(orderId)) return json({ error: "Invalid PayPal order ID." }, 400);

  try {
    const store = paypalStore(env);
    const key = `orders/${orderId}`;
    const record = await store.get(key, "json");
    if (!record) return json({ error: "This order was not created by the Breezy SMP store." }, 404);
    if (!record.minecraftUuid || record.minecraftUuid.toLowerCase() !== player.uuid.toLowerCase()) {
      return json({ error: "This order belongs to a different linked Minecraft account." }, 403);
    }
    if (record.status === "COMPLETED") {
      return json({ ok: true, status: "COMPLETED", message: "This Sandbox order was already recorded." });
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

    const updated = {
      ...record,
      status: "COMPLETED",
      captureId: capture.id,
      payerId: order.payer?.payer_id || null,
      completedAt: new Date().toISOString(),
      deliveryStatus: "PENDING"
    };
    await store.put(key, JSON.stringify(updated));

    return json({
      ok: true,
      status: "COMPLETED",
      orderReference: record.reference,
      message: "Sandbox payment verified and recorded. Minecraft delivery is not connected yet."
    });
  } catch (error) {
    console.error("Capture order error", error);
    return json({ error: "The secure Sandbox payment verification service failed. Contact store support before retrying." }, 500);
  }
}
