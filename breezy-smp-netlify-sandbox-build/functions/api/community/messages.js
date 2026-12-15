import {getPlayer,ensureCommunity,json} from "../../_lib/community.js";

export async function onRequest({request,env}) {
  const me=await getPlayer(request,env);
  if(!me) return json({error:"Sign in first."},401);
  const db=env.BREEZY_LINK_DB;
  await ensureCommunity(db);
  const now=Math.floor(Date.now()/1000);
  await db.prepare("INSERT INTO breezy_players(uuid,username,updated_at) VALUES(?,?,?) ON CONFLICT(uuid) DO UPDATE SET username=excluded.username,updated_at=excluded.updated_at").bind(me.uuid,me.username,now).run();

  const isFriend=async other=>!!(await db.prepare("SELECT 1 FROM breezy_friends WHERE player_uuid=? AND friend_uuid=?").bind(me.uuid,other).first());
  const isBlocked=async other=>!!(await db.prepare("SELECT 1 FROM breezy_blocks WHERE (player_uuid=? AND blocked_uuid=?) OR (player_uuid=? AND blocked_uuid=?)").bind(me.uuid,other,other,me.uuid).first());

  if(request.method==="GET") {
    const other=new URL(request.url).searchParams.get("with");
    if(!other) {
      const rows=await db.prepare(`
        SELECT p.uuid,p.username,
          (SELECT message FROM breezy_direct_messages m WHERE (m.sender_uuid=? AND m.receiver_uuid=p.uuid) OR (m.sender_uuid=p.uuid AND m.receiver_uuid=?) ORDER BY m.id DESC LIMIT 1) AS last_message,
          (SELECT created_at FROM breezy_direct_messages m WHERE (m.sender_uuid=? AND m.receiver_uuid=p.uuid) OR (m.sender_uuid=p.uuid AND m.receiver_uuid=?) ORDER BY m.id DESC LIMIT 1) AS last_at,
          (SELECT COUNT(*) FROM breezy_direct_messages m WHERE m.sender_uuid=p.uuid AND m.receiver_uuid=? AND m.read_at IS NULL) AS unread
        FROM breezy_friends f JOIN breezy_players p ON p.uuid=f.friend_uuid
        WHERE f.player_uuid=? ORDER BY COALESCE(last_at,0) DESC,p.username
      `).bind(me.uuid,me.uuid,me.uuid,me.uuid,me.uuid,me.uuid).all();
      return json({conversations:(rows.results||[]).filter(p=>!p.unread || p.unread>=0)});
    }
    if(!/^[a-f0-9]{32}$/.test(other)||other===me.uuid) return json({error:"Choose a valid friend."},400);
    if(!await isFriend(other)) return json({error:"Private messages are only available between friends."},403);
    if(await isBlocked(other)) return json({error:"Messaging is unavailable for this player."},403);
    await db.prepare("UPDATE breezy_direct_messages SET read_at=? WHERE sender_uuid=? AND receiver_uuid=? AND read_at IS NULL").bind(now,other,me.uuid).run();
    const rows=await db.prepare("SELECT id,sender_uuid,receiver_uuid,message,created_at,read_at FROM breezy_direct_messages WHERE (sender_uuid=? AND receiver_uuid=?) OR (sender_uuid=? AND receiver_uuid=?) ORDER BY id DESC LIMIT 100").bind(me.uuid,other,other,me.uuid).all();
    return json({messages:(rows.results||[]).reverse(),with:other});
  }

  if(request.method!=="POST") return json({error:"Method not allowed."},405);
  let body; try { body=await request.json(); } catch { return json({error:"Invalid request."},400); }
  const other=String(body.to||"");
  const message=String(body.message||"").trim();
  if(!/^[a-f0-9]{32}$/.test(other)||other===me.uuid) return json({error:"Choose a valid friend."},400);
  if(message.length<1||message.length>300) return json({error:"Messages must be 1–300 characters."},400);
  if(!await isFriend(other)) return json({error:"You can only message accepted friends."},403);
  if(await isBlocked(other)) return json({error:"Messaging is unavailable for this player."},403);
  const recent=await db.prepare("SELECT COUNT(*) AS n FROM breezy_direct_messages WHERE sender_uuid=? AND created_at>?").bind(me.uuid,now-60).first();
  if(recent.n>=10) return json({error:"Slow down — you can send 10 private messages per minute."},429);
  await db.prepare("INSERT INTO breezy_direct_messages(sender_uuid,receiver_uuid,message,created_at) VALUES(?,?,?,?)").bind(me.uuid,other,message,now).run();
  return json({ok:true});
}
