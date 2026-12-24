import { linkedMinecraftAccount, json } from "../../_shared/link-account.js";
import { paypalToken, paypalRequest, paypalEnvironment } from "../../_shared/paypal.js";
const PLANS = {
  "breezy-plus": { env: "PAYPAL_PLAN_BREEZY_PLUS", price: "2.49" },
  "breezy-plus-plus": { env: "PAYPAL_PLAN_BREEZY_PLUS_PLUS", price: "4.99" },
  "breezy-plus-plus-plus": { env: "PAYPAL_PLAN_BREEZY_PLUS_PLUS_PLUS", price: "8.49" }
};
export async function onRequestPost({ request, env }) {
  if (!env.BREEZY_LINK_DB) return json({ error: "Subscription storage is not configured." }, 503);
  if (paypalEnvironment(env) !== "sandbox") return json({ error: "Live recurring billing is disabled until sandbox testing is complete." }, 503);
  const account = await linkedMinecraftAccount(request, env).catch(() => null);
  if (!account) return json({ error: "Sign in with BreezyLink first." }, 401);
  const body = await request.json().catch(() => null);
  const plan = typeof body?.plan === "string" ? body.plan : "";
  const selected = PLANS[plan];
  if (!selected) return json({ error: "Choose a valid Breezy+ plan." }, 400);
  const planId = env[selected.env];
  if (!planId) return json({ error: "This recurring PayPal plan has not been configured yet." }, 503);
  try {
    const now = Math.floor(Date.now() / 1000);
    const current = await env.BREEZY_LINK_DB.prepare(
      "SELECT status, expires_at, cancel_at_period_end, created_at FROM breezy_subscriptions WHERE minecraft_uuid = ? AND status IN ('APPROVAL_PENDING','ACTIVE','CANCELLED') ORDER BY updated_at DESC LIMIT 1"
    ).bind(account.uuid).first();
    if (current?.status === "APPROVAL_PENDING" && current.created_at > now - 1800) {
      return json({ error: "You already have a pending PayPal approval. Finish it or wait 30 minutes before starting another." }, 409);
    }
    if (current && ["ACTIVE","CANCELLED"].includes(current.status) && (current.expires_at == null || current.expires_at > now)) {
      return json({ error: current.cancel_at_period_end
        ? "Your current paid Breezy+ period is still active. You can start another plan after it expires."
        : "You already have a Breezy+ subscription. Cancel its renewal or wait for its paid period to end before switching tiers." }, 409);
    }
    if (current?.status === "APPROVAL_PENDING") {
      await env.BREEZY_LINK_DB.prepare("UPDATE breezy_subscriptions SET status = 'EXPIRED', expires_at = ?, updated_at = ? WHERE minecraft_uuid = ? AND status = 'APPROVAL_PENDING'")
        .bind(now, now, account.uuid).run();
    }
    const token = await paypalToken(env);
    const { response, data } = await paypalRequest(env, "/v1/billing/subscriptions", token, {
      method: "POST",
      headers: { "PayPal-Request-Id": crypto.randomUUID() },
      body: JSON.stringify({
        plan_id: planId,
        custom_id: account.uuid,
        application_context: {
          brand_name: "Breezy SMP",
          user_action: "SUBSCRIBE_NOW",
          return_url: new URL("/login.html?subscription=success", request.url).toString(),
          cancel_url: new URL("/login.html?subscription=cancelled", request.url).toString()
        }
      })
    });
    if (!response.ok || !data.id) {
      console.error("PayPal subscription create failed", data);
      return json({ error: "PayPal could not start the subscription." }, 502);
    }
    const approval = (data.links || []).find(link => link.rel === "approve")?.href;
    if (!approval) return json({ error: "PayPal did not return an approval link." }, 502);
    const now = Math.floor(Date.now() / 1000);
    await env.BREEZY_LINK_DB.prepare(
      "INSERT OR REPLACE INTO breezy_subscriptions (paypal_subscription_id, minecraft_uuid, minecraft_username, plan, status, created_at, updated_at) VALUES (?, ?, ?, ?, 'APPROVAL_PENDING', ?, ?)"
    ).bind(data.id, account.uuid, account.username, plan, now, now).run();
    return json({ id: data.id, approvalUrl: approval, environment: paypalEnvironment(env) });
  } catch (error) {
    console.error("Subscription create failed", error);
    return json({ error: "The subscription service could not be reached." }, 500);
  }
}