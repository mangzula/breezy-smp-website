import { IS_SANDBOX, json, paypalRequest, paypalToken, webhookStore } from "./_paypal.mjs";

export default async function handler(request) {
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  if (!IS_SANDBOX) return json({ error: "This store build only supports Sandbox webhooks." }, 403);
  const webhookId = process.env.PAYPAL_WEBHOOK_ID;
  if (!webhookId) return json({ error: "Sandbox webhook ID is not configured." }, 503);
  const raw = await request.text();
  let event;
  try { event = JSON.parse(raw); } catch { return json({ error: "Invalid webhook JSON." }, 400); }
  const h = request.headers;
  const transmission = {
    auth_algo: h.get("paypal-auth-algo"), cert_url: h.get("paypal-cert-url"),
    transmission_id: h.get("paypal-transmission-id"), transmission_sig: h.get("paypal-transmission-sig"),
    transmission_time: h.get("paypal-transmission-time"), webhook_id: webhookId, webhook_event: event
  };
  if (Object.values(transmission).some(value => !value)) return json({ error: "Required PayPal signature headers are missing." }, 400);
  try {
    const token = await paypalToken();
    const { response, data } = await paypalRequest("/v1/notifications/verify-webhook-signature", token, { method: "POST", body: JSON.stringify(transmission) });
    if (!response.ok || data.verification_status !== "SUCCESS") return json({ error: "PayPal webhook signature verification failed." }, 400);
    const id = typeof event.id === "string" ? event.id : null;
    if (id) await webhookStore().setJSON(`events/${id}`, { eventId: id, eventType: event.event_type || "UNKNOWN", receivedAt: new Date().toISOString(), verified: true }, { onlyIfNew: true });
    return json({ received: true });
  } catch (error) {
    console.error("Webhook verification error", error);
    return json({ error: "Webhook verification service failed." }, 500);
  }
}
