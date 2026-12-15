import { json, paypalRequest, paypalStore, paypalToken, sandboxOnly } from "../../_shared/paypal.js";

export async function onRequestPost({ request, env }) {
  if (!sandboxOnly(env)) return json({ error: "This store build only supports Sandbox webhooks." }, 403);
  if (!env.PAYPAL_WEBHOOK_ID) return json({ error: "Sandbox webhook ID is not configured." }, 503);

  const raw = await request.text();
  let event;
  try {
    event = JSON.parse(raw);
  } catch {
    return json({ error: "Invalid webhook JSON." }, 400);
  }

  const headers = request.headers;
  const transmission = {
    auth_algo: headers.get("paypal-auth-algo"),
    cert_url: headers.get("paypal-cert-url"),
    transmission_id: headers.get("paypal-transmission-id"),
    transmission_sig: headers.get("paypal-transmission-sig"),
    transmission_time: headers.get("paypal-transmission-time"),
    webhook_id: env.PAYPAL_WEBHOOK_ID,
    webhook_event: event
  };

  if (Object.values(transmission).some(value => !value)) {
    return json({ error: "Required PayPal signature headers are missing." }, 400);
  }

  try {
    const token = await paypalToken(env);
    const { response, data } = await paypalRequest(
      "/v1/notifications/verify-webhook-signature",
      token,
      { method: "POST", body: JSON.stringify(transmission) }
    );

    if (!response.ok || data.verification_status !== "SUCCESS") {
      return json({ error: "PayPal webhook signature verification failed." }, 400);
    }

    const id = typeof event.id === "string" ? event.id : null;
    if (id) {
      const store = paypalStore(env);
      await store.put(`events/${id}`, JSON.stringify({
        eventId: id,
        eventType: event.event_type || "UNKNOWN",
        receivedAt: new Date().toISOString(),
        verified: true
      }));
    }
    return json({ received: true });
  } catch (error) {
    console.error("Webhook verification error", error);
    return json({ error: "Webhook verification service failed." }, 500);
  }
}
