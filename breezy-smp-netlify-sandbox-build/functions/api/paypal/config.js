import { json, paypalConfigured, sandboxOnly } from "../../_shared/paypal.js";

export async function onRequestGet({ env }) {
  if (!sandboxOnly(env)) {
    return json({ error: "This store build only allows PayPal Sandbox checkout." }, 503);
  }
  if (!paypalConfigured(env)) {
    return json({ error: "PayPal Sandbox is not configured on Cloudflare yet." }, 503);
  }
  return json({
    clientId: env.PAYPAL_CLIENT_ID,
    currency: "USD",
    environment: "sandbox"
  });
}
