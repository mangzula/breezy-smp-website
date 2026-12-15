import {getPlayer,ensureCommunity,json} from "../../_lib/community.js";
export async function onRequest({request,env}) {
  const me=await getPlayer(request,env);
  if(!me) return json({error:"Sign in first."},401);
  const db=env.BREEZY_LINK_DB;
  await ensureCommunity(db);
  const now=Math.floor(Date.now()/1000);
  await db.prepare("INSERT INTO breezy_players(uuid,username,updated_at) VALUES(?,?,?) ON CONFLICT(uuid) DO UPDATE SET username=excluded.username,updated_at=excluded.updated_at").bind(me.uuid,me.username,now).run();
  await db.prepare("CREATE TABLE IF NOT EXISTS breezy_player_profiles (uuid TEXT PRIMARY KEY, bio TEXT NOT NULL DEFAULT '', updated_at INTEGER NOT NULL)").run();
  if(request.method==="GET") {
    const username=new URL(request.url).searchParams.get("username");
    if(username) {
      const player=await db.prepare("SELECT uuid,username FROM breezy_players WHERE username=? COLLATE NOCASE").bind(username.slice(0,16)).first();
      if(!player) return json({error:"Player not found."},404);
      const profile=await db.prepare("SELECT bio FROM breezy_player_profiles WHERE uuid=?").bind(player.uuid).first();
      return json({uuid:player.uuid,username:player.username,bio:profile?.bio||""});
    }
    const profile=await db.prepare("SELECT bio FROM breezy_player_profiles WHERE uuid=?").bind(me.uuid).first();
    return json({uuid:me.uuid,username:me.username,bio:profile?.bio||""});
  }
  if(request.method!=="POST") return json({error:"Method not allowed."},405);
  let body; try { body=await request.json(); } catch { return json({error:"Invalid request."},400); }
  const bio=String(body.bio||"").trim();
  if(bio.length>160) return json({error:"Bio must be 160 characters or fewer."},400);
  await db.prepare("INSERT INTO breezy_player_profiles(uuid,bio,updated_at) VALUES(?,?,?) ON CONFLICT(uuid) DO UPDATE SET bio=excluded.bio,updated_at=excluded.updated_at").bind(me.uuid,bio,now).run();
  return json({ok:true,bio});
}
