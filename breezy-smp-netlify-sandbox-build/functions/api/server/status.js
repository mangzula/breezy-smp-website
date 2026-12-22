export async function onRequestGet() {
  try {
    const response = await fetch("https://api.mcsrvstat.us/3/play.breezysmp.net", {
      headers: { "User-Agent": "BreezySMP-Website/3.0" },
      signal: AbortSignal.timeout(8000)
    });

    if (!response.ok) {
      throw new Error(`Status provider returned ${response.status}`);
    }

    const data = await response.json();
    const online = data.online === true;

    return Response.json({
      online,
      playersOnline: online ? Number(data.players?.online || 0) : 0,
      maxPlayers: online && Number.isFinite(Number(data.players?.max))
        ? Number(data.players.max)
        : null,
      version: online ? (data.version || data.protocol?.name || null) : null,
      checkedAt: new Date().toISOString()
    }, {
      headers: {
        "Cache-Control": "public, max-age=30, stale-while-revalidate=60"
      }
    });
  } catch (error) {
    console.error("Minecraft server status lookup failed", error);
    return Response.json({
      online: null,
      playersOnline: null,
      maxPlayers: null,
      version: null,
      unavailable: true
    }, {
      headers: { "Cache-Control": "public, max-age=15" }
    });
  }
}
