import { json } from "../../_shared/paypal.js";
const PLAN_HOMES = { "breezy-plus": 9, "breezy-plus-plus": 27, "breezy-plus-plus-plus": 90 };
export async function onRequestGet({ request, env }) {
  const expected = String(env.BREEZY_STORE_DELIVERY_TOKEN || env.BREEZY_STORE_TOKEN || env.breezy_store_token || "").trim();
  const auth = request.headers.get("Authorization") || "";
  if (!expected || auth !== "Bearer " + expected) return json({ error: "Unauthorized." }, 401);
  if (!env.BREEZY_LINK_DB) return json({ error: "Subscription storage unavailable." }, 503);
  try {
    const now = Math.floor(Date.now() / 1000);
    const result = await env.BREEZY_LINK_DB.prepare(
      "SELECT minecraft_uuid, minecraft_username, plan, status, expires_at FROM breezy_subscriptions WHERE status IN ('ACTIVE','CANCELLED') AND expires_at > ?"
    ).bind(now).all();
    return json({ subscriptions: (result.results || []).map(row => ({
      uuid: row.minecraft_uuid, username: row.minecraft_username, plan: row.plan,
      homes: PLAN_HOMES[row.plan] || 0, expiresAt: row.expires_at
    })) });
  } catch (error) {
    console.error("Server subscription sync failed", error);
    return json({ error: "Could not load active subscriptions." }, 500);
  }
}