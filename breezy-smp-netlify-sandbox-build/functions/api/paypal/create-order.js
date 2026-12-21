import {
  cents, json, normalizeCart, paypalRequest, paypalStore, paypalToken, sandboxOnly
} from "../../_shared/paypal.js";

const hex = bytes => [...new Uint8Array(bytes)].map(b => b.toString(16).padStart(2, "0")).join("");
async function digest(value) {
  return hex(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value)));
}

async function linkedAccount(request, env) {
  if (!env.BREEZY_LINK_DB) return null;
  const cookie = request.headers.get("Cookie") || "";
  const token = cookie.match(/(?:^|;\\s*)breezy_session=([a-f0-9]{64})(?:;|$)/)?.[1];
  if (!token) return null;
  const row = await env.BREEZY_LINK_DB.prepare(
    "SELECT minecraft_uuid, minecraft_username, expires_at FROM breezy_web_sessions WHERE token_hash = ?"
  ).bind(await digest(token)).first();
  if (!row || row.expires_at <= Math.floor(Date.now() / 1000)) return null;
  const uuid = String(row.minecraft_uuid || "").replace(/-/g, "").toLowerCase();
  if (!/^[a-f0-9]{32}$/.test(uuid) || !/^[A-Za-z0-9_]{3,16}$/.test(row.minecraft_username || "")) return null;
  return { uuid, username: row.minecraft_username };
}

export async function onRequestPost({ request, env }) {
  if (!sandboxOnly(env)) return json({ error: "This store build only supports Sandbox checkout." }, 403);
  if (!env.BREEZY_LINK_DB) return json({ error: "Verified BreezyLink accounts are unavailable. Store checkout is paused." }, 503);

  const account = await linkedAccount(request, env).catch(() => null);
  if (!account) return json({ error: "Log in with your linked Minecraft account before checkout." }, 401);

  const body = await request.json().catch(() => null);
  const cart = normalizeCart(body?.items);
  if (!cart) return json({ error: "Your cart is invalid. Refresh the page and try again." }, 400);

  const totalCents = cart.reduce((sum, line) => sum + cents(line.product.price) * line.quantity, 0);
  if (totalCents < 1 || totalCents > 100000) {
    return json({ error: "Cart total is outside the allowed test range." }, 400);
  }

  try {
    const store = paypalStore(env);
    const token = await paypalToken(env);
    const reference = crypto.randomUUID();
    const purchaseItems = cart.map(({ product, quantity }) => ({
      name: product.name.slice(0, 127),
      description: product.sku.slice(0, 127),
      quantity: String(quantity),
      unit_amount: { currency_code: "USD", value: product.price.toFixed(2) },
      category: "DIGITAL_GOODS"
    }));
    const total = (totalCents / 100).toFixed(2);
    const payload = {
      intent: "CAPTURE",
      purchase_units: [{
        reference_id: "breezy-store",
        custom_id: reference,
        description: "Breezy SMP Store — Sandbox test only",
        amount: {
          currency_code: "USD",
          value: total,
          breakdown: { item_total: { currency_code: "USD", value: total } }
        },
        items: purchaseItems
      }],
      application_context: {
        brand_name: "Breezy SMP",
        shipping_preference: "NO_SHIPPING",
        user_action: "PAY_NOW"
      }
    };

    const { response, data } = await paypalRequest("/v2/checkout/orders", token, {
      method: "POST",
      headers: { "PayPal-Request-Id": reference },
      body: JSON.stringify(payload)
    });

    if (!response.ok || !data.id) {
      console.error("PayPal create order failed", data);
      return json({ error: "PayPal could not create the Sandbox order. Check the Sandbox app configuration." }, 502);
    }

    const record = {
      orderId: data.id,
      reference,
      minecraftUuid: account.uuid,
      username: account.username,
      items: cart.map(({ id, quantity, product }) => ({
        id, name: product.name, sku: product.sku, unitPrice: product.price, quantity
      })),
      total,
      currency: "USD",
      status: "CREATED",
      deliveryStatus: "NOT_CONNECTED",
      environment: "sandbox",
      createdAt: new Date().toISOString()
    };

    await store.put(`orders/${data.id}`, JSON.stringify(record));
    return json({ id: data.id });
  } catch (error) {
    console.error("Create order error", error);
    return json({ error: "The secure Sandbox checkout service could not be reached. Please try again shortly." }, 500);
  }
}
