const KEY = "registered-players/latest";

export async function onRequest(context) {
  const { request, env } = context;
  const headers = {
    "Cache-Control": "public, max-age=30, stale-while-revalidate=60"
  };

  if (request.method === "GET") {
    if (!env.BREEZY_STATS_KV) {
      return Response.json({
        minecraftPlayersJoined: null,
        updatedAt: null,
        connected: false,
        setupRequired: true
      }, { headers });
    }

    const stats = await env.BREEZY_STATS_KV.get(KEY, "json");
    // The existing plugin payload counts Minecraft accounts that joined the
    // server. It does not count website registrations.
    const count = stats?.minecraftPlayersJoined ?? stats?.registeredPlayers;
    const valid = Number.isSafeInteger(count) && count >= 0;

    return Response.json({
      minecraftPlayersJoined: valid ? count : null,
      updatedAt: stats?.updatedAt || null,
      connected: valid,
      setupRequired: false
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
  const minecraftPlayersJoined = Number(body?.minecraftPlayersJoined ?? body?.registeredPlayers);
  if (!Number.isSafeInteger(minecraftPlayersJoined) || minecraftPlayersJoined < 0 || minecraftPlayersJoined > 10000000) {
    return Response.json({
      error: "minecraftPlayersJoined must be a valid non-negative integer."
    }, { status: 400 });
  }

  const saved = { minecraftPlayersJoined, updatedAt: new Date().toISOString() };
  await env.BREEZY_STATS_KV.put(KEY, JSON.stringify(saved));
  return Response.json({ ok: true, ...saved }, { headers: { "Cache-Control": "no-store" } });
}
