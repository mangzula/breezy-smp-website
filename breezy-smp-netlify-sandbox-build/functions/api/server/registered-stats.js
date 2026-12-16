const KEY = "registered-players/latest";

export async function onRequest(context) {
  const { request, env } = context;
  const headers = {
    "Cache-Control": "public, max-age=30, stale-while-revalidate=60"
  };

  if (request.method === "GET") {
    if (!env.BREEZY_STATS_KV) {
      return Response.json({
        registeredPlayers: null,
        updatedAt: null,
        connected: false,
        setupRequired: true
      }, { headers });
    }

    const stats = await env.BREEZY_STATS_KV.get(KEY, "json");
    const valid = Number.isSafeInteger(stats?.registeredPlayers);

    return Response.json({
      registeredPlayers: valid ? stats.registeredPlayers : null,
      updatedAt: stats?.updatedAt || null,
      connected: valid
    }, { headers });
  }

  if (request.method !== "POST") {
    return Response.json({ error: "Method not allowed." }, {
      status: 405,
      headers: { Allow: "GET, POST" }
    });
  }

  const expected = env.BREEZY_STATS_TOKEN;
  const supplied = request.headers.get("x-breezy-stats-token");
  if (!expected || !supplied || supplied !== expected) {
    return Response.json({ error: "Unauthorized stats update." }, { status: 401 });
  }

  if (!env.BREEZY_STATS_KV) {
    return Response.json({ error: "Stats storage is not configured." }, { status: 503 });
  }

  const body = await request.json().catch(() => null);
  const registeredPlayers = Number(body?.registeredPlayers);
  if (!Number.isSafeInteger(registeredPlayers) || registeredPlayers < 0 || registeredPlayers > 10000000) {
    return Response.json({
      error: "registeredPlayers must be a valid non-negative integer."
    }, { status: 400 });
  }

  const updatedAt = new Date().toISOString();
  const players = body?.players;
  if (players !== undefined && (!Array.isArray(players) || players.length > 200)) {
    return Response.json({ error: "players must be an array with at most 200 records." }, { status: 400 });
  }
  const records = [];
  for (const entry of players || []) {
    const uuid = String(entry?.uuid || "").replace(/-/g, "").toLowerCase();
    const username = String(entry?.username || "");
    const playtimeMinutes = Number(entry?.playtimeMinutes);
    const kills = Number(entry?.kills);
    const deaths = Number(entry?.deaths);
    if (!/^[a-f0-9]{32}$/.test(uuid)
        || !/^[A-Za-z0-9_]{3,16}$/.test(username)
        || !Number.isSafeInteger(playtimeMinutes) || playtimeMinutes < 0
        || !Number.isSafeInteger(kills) || kills < 0
        || !Number.isSafeInteger(deaths) || deaths < 0) {
      return Response.json({ error: "One or more player stat records are invalid." }, { status: 400 });
    }
    records.push({ uuid, username, playtimeMinutes, kills, deaths, updatedAt });
  }

  const saved = { registeredPlayers, updatedAt };
  try {
    await Promise.all([
      env.BREEZY_STATS_KV.put(KEY, JSON.stringify(saved)),
      ...records.map(record => env.BREEZY_STATS_KV.put(`player-stats/${record.uuid}`, JSON.stringify(record)))
    ]);
    return Response.json({ ok: true, ...saved, playerRecords: records.length }, { headers: { "Cache-Control": "no-store" } });
  } catch (error) {
    console.error("Stats update failed", error);
    return Response.json({ error: "Could not save server stats." }, { status: 500 });
  }
}
