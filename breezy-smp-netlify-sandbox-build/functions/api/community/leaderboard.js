import { json } from "../../_lib/community.js";

export async function onRequestGet({ env }) {
  const kv = env.BREEZY_STATS_KV;
  if (!kv) return json({ entries: [], connected: false });
  try {
    const records = [];
    let cursor;
    let pages = 0;
    do {
      const options = { prefix: "player-data/", limit: 1000 };
      if (cursor) options.cursor = cursor;
      const page = await kv.list(options);
      for (const key of page.keys || []) {
        const player = await kv.get(key.name, "json");
        const money = Number(player?.money);
        if (!/^[A-Za-z0-9_]{3,16}$/.test(String(player?.username || ""))
            || !Number.isFinite(money) || money <= 0) continue;
        records.push({ username: player.username, money: money.toFixed(2) });
      }
      cursor = page.list_complete ? undefined : page.cursor;
      pages++;
    } while (cursor && pages < 5);

    records.sort((a, b) => Number(b.money) - Number(a.money));
    return json({
      entries: records.slice(0, 10).map((entry, index) => ({ rank: index + 1, ...entry })),
      updatedAt: new Date().toISOString(),
      connected: true
    });
  } catch (error) {
    console.error("Public leaderboard lookup failed", error);
    return json({ error: "Could not load the leaderboard." }, 500);
  }
}
