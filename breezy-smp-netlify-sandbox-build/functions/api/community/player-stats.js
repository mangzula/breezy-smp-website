import { getPlayer, json } from "../../_lib/community.js";

export async function onRequestGet({ request, env }) {
  const player = await getPlayer(request, env);
  if (!player) return json({ error: "Sign in with your linked Minecraft account." }, 401);
  const kv = env.BREEZY_STATS_KV;
  if (!kv) return json({ error: "Player stats are not configured." }, 503);

  try {
    const uuid = String(player.uuid).replace(/-/g, "").toLowerCase();
    const stats = await kv.get(`player-stats/${uuid}`, "json");
    return json({
      username: player.username,
      playtimeMinutes: Number.isSafeInteger(stats?.playtimeMinutes) ? stats.playtimeMinutes : 0,
      kills: Number.isSafeInteger(stats?.kills) ? stats.kills : 0,
      deaths: Number.isSafeInteger(stats?.deaths) ? stats.deaths : 0,
      updatedAt: stats?.updatedAt ?? null
    });
  } catch (error) {
    console.error("Player stats lookup failed", error);
    return json({ error: "Could not load player stats." }, 500);
  }
}
