import { json } from "../../_lib/community.js";

function authorized(request, env) {
  const expected = env.BREEZY_STORE_TOKEN;
  return Boolean(expected && request.headers.get("Authorization") === `Bearer ${expected}`);
}

export async function onRequestPost({ request, env }) {
  if (!authorized(request, env)) return json({ error: "Unauthorized." }, 401);
  const kv = env.BREEZY_STATS_KV;
  if (!kv) return json({ error: "Player data storage is not configured." }, 503);

  const body = await request.json().catch(() => null);
  if (!Array.isArray(body?.players) || body.players.length > 200) {
    return json({ error: "Invalid player data batch." }, 400);
  }

  const updatedAt = new Date().toISOString();
  const records = [];
  for (const entry of body.players) {
    const uuid = String(entry?.uuid || "").replace(/-/g, "").toLowerCase();
    const username = String(entry?.username || "");
    const money = String(entry?.money ?? "");
    const mangcoins = Number(entry?.mangcoins);
    if (!/^[a-f0-9]{32}$/.test(uuid)
        || !/^[A-Za-z0-9_]{3,16}$/.test(username)
        || !/^\d{1,15}(?:\.\d{1,2})?$/.test(money)
        || !Number.isSafeInteger(mangcoins) || mangcoins < 0) {
      return json({ error: "One or more player records are invalid." }, 400);
    }
    records.push({ uuid, username, money: Number(money).toFixed(2), mangcoins, updatedAt });
  }

  try {
    await Promise.all(records.map(record =>
      kv.put(`player-data/${record.uuid}`, JSON.stringify(record))
    ));
    return json({ ok: true, updated: records.length, updatedAt });
  } catch (error) {
    console.error("Player data sync failed", error);
    return json({ error: "Could not save player data." }, 500);
  }
}
