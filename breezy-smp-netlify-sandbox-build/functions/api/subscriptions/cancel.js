import { linkedMinecraftAccount, json } from "../../_shared/link-account.js";
import { paypalToken, paypalRequest } from "../../_shared/paypal.js";
export async function onRequestPost({ request, env }) {
  if (!env.BREEZY_LINK_DB) return json({ error: "Subscription storage is not configured." }, 503);
  const account = await linkedMinecraftAccount(request, env).catch(() => null);
  if (!account) return json({ error: "Sign in with BreezyLink first." }, 401);
  try {
    const row = await env.BREEZY_LINK_DB.prepare(
      "SELECT paypal_subscription_id FROM breezy_subscriptions WHERE minecraft_uuid = ? AND status = 'ACTIVE' ORDER BY updated_at DESC LIMIT 1"
    ).bind(account.uuid).first();
    if (!row) return json({ error: "No active subscription was found." }, 404);
    const token = await paypalToken(env);
    const { response, data } = await paypalRequest(env,
      "/v1/billing/subscriptions/" + encodeURIComponent(row.paypal_subscription_id) + "/cancel",
      token, { method: "POST", body: JSON.stringify({ reason: "Cancelled by Breezy SMP member" }) });
    if (!response.ok && response.status !== 204) {
      console.error("PayPal subscription cancel failed", data);
      return json({ error: "PayPal could not cancel the subscription." }, 502);
    }
    const now = Math.floor(Date.now() / 1000);
    await env.BREEZY_LINK_DB.prepare(
      "UPDATE breezy_subscriptions SET cancel_at_period_end = 1, updated_at = ? WHERE paypal_subscription_id = ?"
    ).bind(now, row.paypal_subscription_id).run();
    return json({ cancelled: true, message: "Renewal cancelled. Your current paid period remains active until it expires." });
  } catch (error) {
    console.error("Subscription cancel failed", error);
    return json({ error: "Could not cancel the subscription." }, 500);
  }
}