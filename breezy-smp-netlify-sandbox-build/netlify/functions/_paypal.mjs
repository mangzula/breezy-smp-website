import { getStore } from "@netlify/blobs";

// This site build is Sandbox-only. There is no Live PayPal API endpoint here.
export const API_BASE = "https://api-m.sandbox.paypal.com";
export const PAYPAL_ENVIRONMENT = (process.env.PAYPAL_ENV || process.env.PAYPAL_ENVIRONMENT || "sandbox").toLowerCase();
export const IS_SANDBOX = PAYPAL_ENVIRONMENT === "sandbox";

export function json(data, status = 200, extraHeaders = {}) {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...extraHeaders }
  });
}

export function orderStore() {
  return getStore("breezy-paypal-orders", { region: "us-east-2" });
}
export function webhookStore() {
  return getStore("breezy-paypal-webhooks", { region: "us-east-2" });
}

export async function paypalToken() {
  const id = process.env.PAYPAL_CLIENT_ID;
  const secret = process.env.PAYPAL_CLIENT_SECRET;
  if (!id || !secret) throw new Error("PayPal Sandbox credentials are missing.");
  const auth = Buffer.from(`${id}:${secret}`).toString("base64");
  const response = await fetch(`${API_BASE}/v1/oauth2/token`, {
    method: "POST",
    headers: { Authorization: `Basic ${auth}`, "Content-Type": "application/x-www-form-urlencoded" },
    body: "grant_type=client_credentials"
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok || !data.access_token) throw new Error("PayPal Sandbox authentication failed.");
  return data.access_token;
}

export async function paypalRequest(path, token, options = {}) {
  const response = await fetch(`${API_BASE}${path}`, {
    ...options,
    headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json", ...(options.headers || {}) }
  });
  const data = await response.json().catch(() => ({}));
  return { response, data };
}

export const CATALOG = {
  "mc-starter": { name: "Starter Mangcoins", price: 0.99, sku: "500 MC" },
  "mc-silver": { name: "Silver Mangcoins", price: 1.99, sku: "1,200 MC" },
  "mc-gold": { name: "Gold Mangcoins", price: 3.99, sku: "2,800 MC" },
  "mc-diamond": { name: "Diamond Mangcoins", price: 6.99, sku: "6,000 MC" },
  "mc-mega": { name: "Mega Mangcoins", price: 12.99, sku: "13,000 MC" },
  "rank-breeze-perm": { name: "Breeze Rank · Permanent", price: 4.99, sku: "Permanent" },
  "rank-breeze-month": { name: "Breeze Rank · 30 days", price: 2.99, sku: "30 days · one-time payment" },
  "rank-gust-perm": { name: "Gust Rank · Permanent", price: 9.99, sku: "Permanent" },
  "rank-gust-month": { name: "Gust Rank · 30 days", price: 5.99, sku: "30 days · one-time payment" },
  "rank-storm-perm": { name: "Storm Rank · Permanent", price: 19.99, sku: "Permanent" },
  "rank-storm-month": { name: "Storm Rank · 30 days", price: 9.99, sku: "30 days · one-time payment" },
};

export function normalizeCart(items) {
  if (!Array.isArray(items) || items.length < 1 || items.length > 30) return null;
  const combined = new Map();
  for (const item of items) {
    if (!item || typeof item.id !== "string" || !CATALOG[item.id]) return null;
    const quantity = Number(item.quantity);
    if (!Number.isInteger(quantity) || quantity < 1 || quantity > 10) return null;
    combined.set(item.id, (combined.get(item.id) || 0) + quantity);
  }
  if ([...combined.values()].some(q => q > 10)) return null;
  return [...combined.entries()].map(([id, quantity]) => ({ id, quantity, product: CATALOG[id] }));
}
export function cents(value) { return Math.round(value * 100); }
