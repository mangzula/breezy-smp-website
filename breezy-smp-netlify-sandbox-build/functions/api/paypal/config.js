import { json, paypalConfigured, paypalEnvironment } from "../../_shared/paypal.js";

export async function onRequestGet({ env }) {
  if (!paypalConfigured(env)) {
    return json({ error: "PayPal is not configured on Cloudflare yet." }, 503);
  }
  return json({
    clientId: env.PAYPAL_CLIENT_ID,
    currency: "USD",
    environment: paypalEnvironment(env)
  });
}
