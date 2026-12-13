import { getStore } from "@netlify/blobs";
import { json } from "./_paypal.mjs";

const STORE = "breezy-server-stats";
const KEY = "registered-players/latest";

export default async function handler(request) {
  const store = getStore(STORE, { region: "us-east-2" });
  if (request.method === "GET") {
    const stats = await store.get(KEY, { type: "json" });
    return json({
      registeredPlayers: Number.isSafeInteger(stats?.registeredPlayers) ? stats.registeredPlayers : null,
      updatedAt: stats?.updatedAt || null,
      connected: Number.isSafeInteger(stats?.registeredPlayers)
    }, 200, { "cache-control": "public, max-age=30, stale-while-revalidate=60" });
  }
  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  const expected = process.env.BREEZY_STATS_TOKEN;
  const supplied = request.headers.get("x-breezy-stats-token");
  if (!expected || !supplied || supplied !== expected) return json({ error: "Unauthorized stats update." }, 401);
  const body = await request.json().catch(() => null);
  const registeredPlayers = Number(body?.registeredPlayers);
  if (!Number.isSafeInteger(registeredPlayers) || registeredPlayers < 0 || registeredPlayers > 10000000) {
    return json({ error: "registeredPlayers must be a valid non-negative integer." }, 400);
  }
  const saved = { registeredPlayers, updatedAt: new Date().toISOString() };
  await store.setJSON(KEY, saved);
  return json({ ok: true, ...saved });
}
