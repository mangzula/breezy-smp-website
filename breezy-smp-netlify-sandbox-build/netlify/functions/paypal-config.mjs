import { IS_SANDBOX, json } from "./_paypal.mjs";

export default async function handler() {
  if (!IS_SANDBOX) return json({ error: "This store build only allows PayPal Sandbox checkout." }, 503);
  const clientId = process.env.PAYPAL_CLIENT_ID;
  if (!clientId || !process.env.PAYPAL_CLIENT_SECRET) return json({ error: "PayPal Sandbox is not configured on Netlify yet." }, 503);
  return json({ clientId, currency: "USD", environment: "sandbox" });
}
