import { getPlayer, ensureCommunity, json } from "../../_lib/community.js";

async function readPublicStats(uuid, env) {
  if (!env.BREEZY_STATS_KV) return { playtimeMinutes: 0, kills: 0, deaths: 0 };
  const key = String(uuid).replace(/-/g, "").toLowerCase();
  const stats = await env.BREEZY_STATS_KV.get(`player-stats/${key}`, "json");
  return {
    playtimeMinutes: Number.isSafeInteger(stats?.playtimeMinutes) ? stats.playtimeMinutes : 0,
    kills: Number.isSafeInteger(stats?.kills) ? stats.kills : 0,
    deaths: Number.isSafeInteger(stats?.deaths) ? stats.deaths : 0
  };
}

export async function onRequest({ request, env }) {
  const db = env.BREEZY_LINK_DB;
  if (!db) return json({ error: "Account storage is not configured." }, 503);
  await ensureCommunity(db);
  await db.prepare("CREATE TABLE IF NOT EXISTS breezy_player_profiles (uuid TEXT PRIMARY KEY, bio TEXT NOT NULL DEFAULT '', updated_at INTEGER NOT NULL)").run();

  if (request.method === "GET") {
    const username = new URL(request.url).searchParams.get("username");
    if (username) {
      const player = await db.prepare("SELECT uuid,username FROM breezy_players WHERE username=? COLLATE NOCASE").bind(username.slice(0, 16)).first();
      if (!player) return json({ error: "Player not found." }, 404);
      const profile = await db.prepare("SELECT bio FROM breezy_player_profiles WHERE uuid=?").bind(player.uuid).first();
      const stats = await readPublicStats(player.uuid, env);
      return json({ uuid: player.uuid, username: player.username, bio: profile?.bio || "", stats });
    }

    const me = await getPlayer(request, env);
    if (!me) return json({ error: "Sign in first." }, 401);
    const now = Math.floor(Date.now() / 1000);
    await db.prepare("INSERT INTO breezy_players(uuid,username,updated_at) VALUES(?,?,?) ON CONFLICT(uuid) DO UPDATE SET username=excluded.username,updated_at=excluded.updated_at").bind(me.uuid, me.username, now).run();
    const profile = await db.prepare("SELECT bio FROM breezy_player_profiles WHERE uuid=?").bind(me.uuid).first();
    const stats = await readPublicStats(me.uuid, env);
    return json({ uuid: me.uuid, username: me.username, bio: profile?.bio || "", stats });
  }

  if (request.method !== "POST") return json({ error: "Method not allowed." }, 405);
  const me = await getPlayer(request, env);
  if (!me) return json({ error: "Sign in first." }, 401);
  const now = Math.floor(Date.now() / 1000);
  await db.prepare("INSERT INTO breezy_players(uuid,username,updated_at) VALUES(?,?,?) ON CONFLICT(uuid) DO UPDATE SET username=excluded.username,updated_at=excluded.updated_at").bind(me.uuid, me.username, now).run();
  let body;
  try { body = await request.json(); } catch { return json({ error: "Invalid request." }, 400); }
  const bio = String(body.bio || "").trim();
  if (bio.length > 160) return json({ error: "Bio must be 160 characters or fewer." }, 400);
  await db.prepare("INSERT INTO breezy_player_profiles(uuid,bio,updated_at) VALUES(?,?,?) ON CONFLICT(uuid) DO UPDATE SET bio=excluded.bio,updated_at=excluded.updated_at").bind(me.uuid, bio, now).run();
  return json({ ok: true, bio });
}
