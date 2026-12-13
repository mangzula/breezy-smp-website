import { json } from "./_paypal.mjs";

export default async function handler() {
  try {
    const response = await fetch("https://api.mcsrvstat.us/3/breezysmp.net", {
      headers: { "User-Agent": "BreezySMP-Website/3.0" },
      signal: AbortSignal.timeout(8000)
    });
    if (!response.ok) throw new Error(`Status provider returned ${response.status}`);
    const data = await response.json();
    const online = data.online === true;
    return json({
      online,
      playersOnline: online ? Number(data.players?.online || 0) : 0,
      maxPlayers: online && Number.isFinite(Number(data.players?.max)) ? Number(data.players.max) : null,
      version: online ? (data.version || data.protocol?.name || null) : null,
      checkedAt: new Date().toISOString()
    }, 200, { "cache-control": "public, max-age=30, stale-while-revalidate=60" });
  } catch (error) {
    console.error("Minecraft server status lookup failed", error);
    return json({ online: null, playersOnline: null, maxPlayers: null, version: null, unavailable: true }, 200, { "cache-control": "public, max-age=15" });
  }
}
