import { getPlayer, json } from "../../_lib/community.js";

export async function onRequestGet({ request, env }) {
  const player = await getPlayer(request, env);
  if (!player) return json({ error: "Sign in with your linked Minecraft account." }, 401);
  const kv = env.BREEZY_STATS_KV;
  if (!kv) return json({ error: "Player data is not configured." }, 503);

  try {
    const uuid = String(player.uuid).replace(/-/g, "").toLowerCase();
    const data = await kv.get(`player-data/${uuid}`, "json");
    return json({
      username: player.username,
      money: data?.money ?? "0.00",
      mangcoins: Number.isSafeInteger(data?.mangcoins) ? data.mangcoins : 0,
      updatedAt: data?.updatedAt ?? null
    });
  } catch (error) {
    console.error("Player data lookup failed", error);
    return json({ error: "Could not load player data." }, 500);
  }
}
