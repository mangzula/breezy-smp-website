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

  const saved = { registeredPlayers, updatedAt: new Date().toISOString() };
  await env.BREEZY_STATS_KV.put(KEY, JSON.stringify(saved));
  return Response.json({ ok: true, ...saved }, { headers: { "Cache-Control": "no-store" } });
}
