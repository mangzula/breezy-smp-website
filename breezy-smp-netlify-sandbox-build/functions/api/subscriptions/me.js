import { linkedMinecraftAccount, json } from "../../_shared/link-account.js";
const PLAN_HOMES = { "breezy-plus": 9, "breezy-plus-plus": 27, "breezy-plus-plus-plus": 90 };
const PLAN_PRICES = { "breezy-plus": "2.49", "breezy-plus-plus": "4.99", "breezy-plus-plus-plus": "8.49" };
export async function onRequestGet({ request, env }) {
  if (!env.BREEZY_LINK_DB) return json({ error: "Subscription storage is not configured." }, 503);
  const account = await linkedMinecraftAccount(request, env).catch(() => null);
  if (!account) return json({ error: "Sign in with BreezyLink first." }, 401);
  try {
    const row = await env.BREEZY_LINK_DB.prepare(
      "SELECT plan, status, started_at, expires_at, next_billing_at, cancel_at_period_end FROM breezy_subscriptions WHERE minecraft_uuid = ? AND status IN ('APPROVAL_PENDING','ACTIVE','SUSPENDED','CANCELLED','EXPIRED') ORDER BY updated_at DESC LIMIT 1"
    ).bind(account.uuid).first();
    return json({ subscription: row ? {
      plan: row.plan, status: row.status, homes: PLAN_HOMES[row.plan] || 0,
      price: PLAN_PRICES[row.plan] || null, startedAt: row.started_at,
      expiresAt: row.expires_at, nextBillingAt: row.next_billing_at,
      cancelAtPeriodEnd: Boolean(row.cancel_at_period_end)
    } : null });
  } catch (error) {
    console.error("Subscription lookup failed", error);
    return json({ error: "Could not load your subscription." }, 500);
  }
}