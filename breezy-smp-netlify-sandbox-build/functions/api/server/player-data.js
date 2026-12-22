import { json } from "../../_shared/paypal.js";

async function authorized(request, env) {
  const expected = env.BREEZY_STORE_DELIVERY_TOKEN || "";
  const supplied = (request.headers.get("Authorization") || "").replace(/^Bearer\s+/i, "");
  if (!expected || !supplied) return false;
  const encoder = new TextEncoder();
  const [expectedHash, suppliedHash] = await Promise.all([
    crypto.subtle.digest("SHA-256", encoder.encode(expected)),
    crypto.subtle.digest("SHA-256", encoder.encode(supplied))
  ]);
  const left = new Uint8Array(expectedHash);
  const right = new Uint8Array(suppliedHash);
  let difference = left.length ^ right.length;
  for (let i = 0; i < Math.max(left.length, right.length); i++) {
    difference |= (left[i] || 0) ^ (right[i] || 0);
  }
  return difference === 0;
}

function canonicalUuid(value) {
  const compact = typeof value === "string" ? value.replace(/-/g, "").toLowerCase() : "";
  if (!/^[a-f0-9]{32}$/.test(compact)) return null;
  return compact.slice(0, 8) + "-" + compact.slice(8, 12) + "-"
    + compact.slice(12, 16) + "-" + compact.slice(16, 20) + "-" + compact.slice(20);
}

export async function onRequestPost({ request, env }) {
  if (!await authorized(request, env)) return json({ error: "Unauthorized." }, 401);
  if (!env.BREEZY_LINK_DB) return json({ error: "Player data database is unavailable." }, 503);

  const body = await request.json().catch(() => null);
  if (!Array.isArray(body?.players) || body.players.length < 1 || body.players.length > 200) {
    return json({ error: "Submit between 1 and 200 player records." }, 400);
  }

  const records = new Map();
  for (const item of body.players) {
    const uuid = canonicalUuid(item?.uuid);
    const username = typeof item?.username === "string" ? item.username : "";
    const money = typeof item?.money === "string" ? item.money : "";
    const mangcoins = item?.mangcoins;
    if (!uuid || !/^[A-Za-z0-9_. -]{1,32}$/.test(username)
        || !/^\d{1,100}(?:\.\d{1,100})?$/.test(money)
        || !Number.isSafeInteger(mangcoins) || mangcoins < 0 || mangcoins > 2147483647) {
      return json({ error: "A player record contains invalid UUID, username, Money, or Mangcoin data." }, 400);
    }
    records.set(uuid, { uuid, username, money, mangcoins });
  }

  const now = Math.floor(Date.now() / 1000);
  const statements = [...records.values()].map(record => env.BREEZY_LINK_DB.prepare(
    "INSERT INTO breezy_player_economy (minecraft_uuid, username, money, mangcoins, updated_at) VALUES (?, ?, ?, ?, ?) ON CONFLICT(minecraft_uuid) DO UPDATE SET username=excluded.username, money=excluded.money, mangcoins=excluded.mangcoins, updated_at=excluded.updated_at"
  ).bind(record.uuid, record.username, record.money, record.mangcoins, now));

  try {
    for (let i = 0; i < statements.length; i += 80) {
      await env.BREEZY_LINK_DB.batch(statements.slice(i, i + 80));
    }
    return json({ ok: true, updated: records.size });
  } catch (error) {
    console.error("Player economy sync failed", error);
    return json({ error: "Could not save player economy data." }, 503);
  }
}
