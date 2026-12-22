export function paypalApi(env) {
  return paypalEnvironment(env) === "live" ? "https://api-m.paypal.com" : "https://api-m.sandbox.paypal.com";
}

export function paypalEnvironment(env) {
  const mode = (env.PAYPAL_ENVIRONMENT || env.PAYPAL_ENV || "sandbox").toLowerCase();
  if (!["live", "sandbox"].includes(mode)) throw new Error("Invalid PayPal environment.");
  return mode;
}

export const CATALOG = {
  "mc-starter": { name: "Starter Mangcoins", price: 0.99, sku: "500 MC" },
  "mc-silver": { name: "Silver Mangcoins", price: 1.99, sku: "1,200 MC" },
  "mc-gold": { name: "Gold Mangcoins", price: 3.99, sku: "2,800 MC" },
  "mc-diamond": { name: "Diamond Mangcoins", price: 6.99, sku: "6,000 MC" },
  "mc-mega": { name: "Mega Mangcoins", price: 12.99, sku: "13,000 MC" },
  "rank-breeze-perm": { name: "Breeze Rank · Permanent", price: 4.99, sku: "Permanent" },
  "rank-gust-perm": { name: "Gust Rank · Permanent", price: 9.99, sku: "Permanent" },
  "rank-storm-perm": { name: "Storm Rank · Permanent", price: 19.99, sku: "Permanent" },
};

export function json(data, status = 200, extraHeaders = {}) {
  return Response.json(data, {
    status,
    headers: {
      "Cache-Control": "no-store",
      ...extraHeaders
    }
  });
}

export function sandboxOnly(env) {
  return (env.PAYPAL_ENVIRONMENT || env.PAYPAL_ENV || "sandbox").toLowerCase() === "sandbox";
}

export function paypalConfigured(env) {
  return Boolean(env.PAYPAL_CLIENT_ID && env.PAYPAL_CLIENT_SECRET);
}

export function normalizeCart(items) {
  if (!Array.isArray(items) || items.length < 1 || items.length > 30) return null;
  const combined = new Map();

  for (const item of items) {
    if (!item || typeof item.id !== "string" || !CATALOG[item.id]) return null;
    const quantity = Number(item.quantity);
    if (!Number.isInteger(quantity) || quantity < 1 || quantity > 10) return null;
    combined.set(item.id, (combined.get(item.id) || 0) + quantity);
  }

  if ([...combined.values()].some(quantity => quantity > 10)) return null;
  return [...combined.entries()].map(([id, quantity]) => ({
    id,
    quantity,
    product: CATALOG[id]
  }));
}

export function cents(value) {
  return Math.round(value * 100);
}

export async function paypalToken(env) {
  if (!paypalConfigured(env)) throw new Error("PayPal credentials are missing.");
  const credentials = btoa(`${env.PAYPAL_CLIENT_ID}:${env.PAYPAL_CLIENT_SECRET}`);
  const response = await fetch(`${paypalApi(env)}/v1/oauth2/token`, {
    method: "POST",
    headers: {
      Authorization: `Basic ${credentials}`,
      "Content-Type": "application/x-www-form-urlencoded"
    },
    body: "grant_type=client_credentials"
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok || !data.access_token) throw new Error("PayPal authentication failed.");
  return data.access_token;
}

export async function paypalRequest(env, path, token, options = {}) {
  const response = await fetch(`${paypalApi(env)}${path}`, {
    ...options,
    headers: {
      Authorization: `Bearer ${token}`,
      "Content-Type": "application/json",
      ...(options.headers || {})
    }
  });
  const data = await response.json().catch(() => ({}));
  return { response, data };
}

export function paypalStore(env) {
  if (!env.BREEZY_PAYPAL_KV) throw new Error("PayPal storage is not configured.");
  return env.BREEZY_PAYPAL_KV;
}
