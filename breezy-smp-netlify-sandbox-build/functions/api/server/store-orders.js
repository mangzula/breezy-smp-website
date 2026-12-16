const json = (data, status = 200) => Response.json(data, {
  status,
  headers: { "Cache-Control": "no-store" }
});

function authorized(request, env) {
  const expected = env.BREEZY_STORE_TOKEN;
  const supplied = request.headers.get("Authorization") || "";
  return Boolean(expected && supplied === `Bearer ${expected}`);
}

function validOrder(record) {
  return record?.status === "COMPLETED"
    && record?.deliveryStatus === "PENDING"
    && /^[a-f0-9]{32}$/i.test(String(record.minecraftUuid || ""))
    && /^[A-Za-z0-9_]{3,16}$/.test(String(record.username || ""))
    && Array.isArray(record.items);
}

export async function onRequestGet({ request, env }) {
  if (!authorized(request, env)) return json({ error: "Unauthorized." }, 401);
  const store = env.BREEZY_PAYPAL_KV;
  if (!store) return json({ error: "Store order storage is not configured." }, 503);

  try {
    const pending = [];
    let cursor;
    let pages = 0;
    do {
      const options = { prefix: "orders/", limit: 1000 };
      if (cursor) options.cursor = cursor;
      const page = await store.list(options);
      for (const key of page.keys || []) {
        const record = await store.get(key.name, "json");
        if (!validOrder(record)) continue;
        pending.push({
          orderId: record.orderId,
          minecraftUuid: record.minecraftUuid,
          username: record.username,
          items: record.items,
          completedAt: record.completedAt
        });
      }
      cursor = page.list_complete ? undefined : page.cursor;
      pages++;
    } while (cursor && pages < 5);

    return json({ orders: pending });
  } catch (error) {
    console.error("Store delivery queue lookup failed", error);
    return json({ error: "Could not read pending store deliveries." }, 500);
  }
}

export async function onRequestPost({ request, env }) {
  if (!authorized(request, env)) return json({ error: "Unauthorized." }, 401);
  const store = env.BREEZY_PAYPAL_KV;
  if (!store) return json({ error: "Store order storage is not configured." }, 503);

  const body = await request.json().catch(() => null);
  const orderId = typeof body?.orderId === "string" ? body.orderId : "";
  const deliveryStatus = String(body?.deliveryStatus || "");
  if (!/^[A-Z0-9-]{8,64}$/i.test(orderId)
      || !["DELIVERED", "NEEDS_MANUAL_REVIEW"].includes(deliveryStatus)) {
    return json({ error: "Invalid delivery acknowledgement." }, 400);
  }

  try {
    const key = `orders/${orderId}`;
    const record = await store.get(key, "json");
    if (!record || record.status !== "COMPLETED") return json({ error: "Verified completed order not found." }, 404);
    if (record.deliveryStatus === deliveryStatus) return json({ ok: true, deliveryStatus });
    if (record.deliveryStatus !== "PENDING") return json({ error: "Order delivery has already been finalized." }, 409);

    await store.put(key, JSON.stringify({
      ...record,
      deliveryStatus,
      deliveryUpdatedAt: new Date().toISOString()
    }));
    return json({ ok: true, deliveryStatus });
  } catch (error) {
    console.error("Store delivery acknowledgement failed", error);
    return json({ error: "Could not update delivery status." }, 500);
  }
}
