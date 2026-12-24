import { json, paypalRequest, paypalToken } from "../../_shared/paypal.js";
const PLANS = {
  "breezy-plus": "PAYPAL_PLAN_BREEZY_PLUS",
  "breezy-plus-plus": "PAYPAL_PLAN_BREEZY_PLUS_PLUS",
  "breezy-plus-plus-plus": "PAYPAL_PLAN_BREEZY_PLUS_PLUS_PLUS"
};
export async function onRequestPost({ request, env }) {
  if (!env.PAYPAL_SUBSCRIPTIONS_WEBHOOK_ID) return json({ error: "Subscription webhook ID is not configured." }, 503);
  if (!env.BREEZY_LINK_DB) return json({ error: "Subscription storage is not configured." }, 503);
  const raw = await request.text();
  let event;
  try { event = JSON.parse(raw); } catch { return json({ error: "Invalid webhook JSON." }, 400); }
  const headers = request.headers;
  const transmission = {
    auth_algo: headers.get("paypal-auth-algo"),
    cert_url: headers.get("paypal-cert-url"),
    transmission_id: headers.get("paypal-transmission-id"),
    transmission_sig: headers.get("paypal-transmission-sig"),
    transmission_time: headers.get("paypal-transmission-time"),
    webhook_id: env.PAYPAL_SUBSCRIPTIONS_WEBHOOK_ID,
    webhook_event: event
  };
  if (Object.values(transmission).some(value => !value)) return json({ error: "Required PayPal signature headers are missing." }, 400);
  try {
    const token = await paypalToken(env);
    const verified = await paypalRequest(env, "/v1/notifications/verify-webhook-signature", token, {
      method: "POST", body: JSON.stringify(transmission)
    });
    if (!verified.response.ok || verified.data.verification_status !== "SUCCESS") {
      return json({ error: "PayPal webhook signature verification failed." }, 400);
    }
    const eventId = typeof event.id === "string" ? event.id : "";
    if (!eventId) return json({ error: "Webhook event ID is missing." }, 400);
    const now = Math.floor(Date.now() / 1000);
    const prior = await env.BREEZY_LINK_DB.prepare(
      "SELECT event_id FROM breezy_subscription_events WHERE event_id = ?"
    ).bind(eventId).first();
    if (prior) return json({ received: true, duplicate: true });

    const type = String(event.event_type || "");
    const resource = event.resource || {};
    let subscriptionId = resource.id;
    if (type.startsWith("PAYMENT.SALE.") && resource.billing_agreement_id) subscriptionId = resource.billing_agreement_id;
    if (!subscriptionId || !type.startsWith("BILLING.SUBSCRIPTION.") && !type.startsWith("PAYMENT.SALE.")) {
      await env.BREEZY_LINK_DB.prepare("INSERT OR IGNORE INTO breezy_subscription_events (event_id, event_type, received_at) VALUES (?, ?, ?)")
        .bind(eventId, type || "UNKNOWN", now).run();
      return json({ received: true, ignored: true });
    }
    const local = await env.BREEZY_LINK_DB.prepare(
      "SELECT minecraft_uuid, minecraft_username, plan FROM breezy_subscriptions WHERE paypal_subscription_id = ?"
    ).bind(subscriptionId).first();
    if (!local) {
      await env.BREEZY_LINK_DB.prepare("INSERT OR IGNORE INTO breezy_subscription_events (event_id, event_type, received_at) VALUES (?, ?, ?)")
        .bind(eventId, type || "UNKNOWN", now).run();
      return json({ received: true, ignored: true });
    }

    const details = await paypalRequest(env,
      "/v1/billing/subscriptions/" + encodeURIComponent(subscriptionId), token, { method: "GET" });
    if (!details.response.ok) {
      console.error("Could not retrieve PayPal subscription details", details.data);
      return json({ error: "Could not verify subscription details." }, 502);
    }
    const sub = details.data;
    const plan = Object.entries(PLANS).find(([, key]) => env[key] && env[key] === sub.plan_id)?.[0] || local.plan;
    const status = ["ACTIVE", "SUSPENDED", "CANCELLED", "EXPIRED"].includes(sub.status) ? sub.status : "APPROVAL_PENDING";
    const startedAt = sub.start_time ? Math.floor(Date.parse(sub.start_time) / 1000) : now;
    const nextBillingAt = sub.billing_info?.next_billing_time
      ? Math.floor(Date.parse(sub.billing_info.next_billing_time) / 1000) : null;
    let expiresAt = nextBillingAt;
    if (!expiresAt && status === "ACTIVE") expiresAt = startedAt + 30 * 86400;
    if (status === "CANCELLED" || status === "EXPIRED") {
      const existing = await env.BREEZY_LINK_DB.prepare(
        "SELECT expires_at FROM breezy_subscriptions WHERE paypal_subscription_id = ?"
      ).bind(subscriptionId).first();
      expiresAt = existing?.expires_at || now;
    }
    await env.BREEZY_LINK_DB.prepare(
      "UPDATE breezy_subscriptions SET plan = ?, status = ?, started_at = ?, expires_at = ?, next_billing_at = ?, updated_at = ? WHERE paypal_subscription_id = ?"
    ).bind(plan, status, startedAt, expiresAt, nextBillingAt, now, subscriptionId).run();
    await env.BREEZY_LINK_DB.prepare("INSERT OR IGNORE INTO breezy_subscription_events (event_id, event_type, received_at) VALUES (?, ?, ?)")
      .bind(eventId, type || "UNKNOWN", now).run();
    return json({ received: true });
  } catch (error) {
    console.error("Subscription webhook failed", error);
    return json({ error: "Subscription webhook processing failed." }, 500);
  }
}