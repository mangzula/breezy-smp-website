import {
  cents, json, normalizeCart, paypalRequest, paypalStore, paypalToken, sandboxOnly
} from "../../_shared/paypal.js";
import { getPlayer } from "../../_lib/community.js";

export async function onRequestPost({ request, env }) {
  if (!sandboxOnly(env)) return json({ error: "This store build only supports Sandbox checkout." }, 403);

  const body = await request.json().catch(() => null);
  const linkedPlayer = await getPlayer(request, env);
  if (!linkedPlayer) return json({ error: "Sign in with your linked Minecraft account before checkout." }, 401);
  const suppliedUsername = typeof body?.minecraftUsername === "string" ? body.minecraftUsername.trim() : "";
  const username = linkedPlayer.username;
  if (suppliedUsername && suppliedUsername.toLowerCase() !== username.toLowerCase()) {
    return json({ error: "The checkout username must match your verified linked Minecraft account." }, 403);
  }
  if (!/^[A-Za-z0-9_]{3,16}$/.test(username)) {
    return json({ error: "Enter a valid Minecraft Java username (3–16 letters, numbers or underscores)." }, 400);
  }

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
      username,
      minecraftUuid: linkedPlayer.uuid,
      items: cart.map(({ id, quantity, product }) => ({
        id, name: product.name, sku: product.sku, unitPrice: product.price, quantity
      })),
      total,
      currency: "USD",
      status: "CREATED",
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
