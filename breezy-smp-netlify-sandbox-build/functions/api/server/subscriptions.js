import { json } from "../../_shared/paypal.js";

export async function onRequestGet({ request, env }) {
  const expected = String(env.BREEZY_STORE_DELIVERY_TOKEN || env.BREEZY_STORE_TOKEN || env.breezy_store_token || "").trim();
  const auth = request.headers.get("Authorization") || "";
  if (!expected || auth !== "Bearer " + expected) return json({ error: "Unauthorized." }, 401);
  return json({ subscriptions: [], discontinued: true });
}
