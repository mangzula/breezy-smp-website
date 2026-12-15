import {getPlayer,ensureCommunity,json} from "../../_lib/community.js";
export async function onRequest({request,env}){
 const me=await getPlayer(request,env); if(!me)return json({error:"Sign in first."},401);
 const db=env.BREEZY_LINK_DB; await ensureCommunity(db);
 const now=Math.floor(Date.now()/1000);
 await db.prepare("INSERT INTO breezy_players(uuid,username,updated_at) VALUES(?,?,?) ON CONFLICT(uuid) DO UPDATE SET username=excluded.username,updated_at=excluded.updated_at").bind(me.uuid,me.username,now).run();
 if(request.method==="GET"){
  const q=new URL(request.url).searchParams.get("q")?.trim()||"";
  if(q){if(q.length<3)return json({players:[]});const rows=await db.prepare("SELECT uuid,username FROM breezy_players WHERE username LIKE ? AND uuid<>? AND uuid NOT IN (SELECT blocked_uuid FROM breezy_blocks WHERE player_uuid=?) AND uuid NOT IN (SELECT player_uuid FROM breezy_blocks WHERE blocked_uuid=?) ORDER BY username LIMIT 10").bind("%"+q.slice(0,16)+"%",me.uuid,me.uuid,me.uuid).all();return json({players:rows.results||[]});}
  const friends=await db.prepare("SELECT p.uuid,p.username FROM breezy_friends f JOIN breezy_players p ON p.uuid=f.friend_uuid WHERE f.player_uuid=? ORDER BY p.username").bind(me.uuid).all();
  const incoming=await db.prepare("SELECT r.id,p.uuid,p.username,r.created_at FROM breezy_friend_requests r JOIN breezy_players p ON p.uuid=r.sender_uuid WHERE r.receiver_uuid=? AND r.status='pending' ORDER BY r.created_at DESC LIMIT 30").bind(me.uuid).all();
  const outgoing=await db.prepare("SELECT r.id,p.uuid,p.username,r.created_at FROM breezy_friend_requests r JOIN breezy_players p ON p.uuid=r.receiver_uuid WHERE r.sender_uuid=? AND r.status='pending' ORDER BY r.created_at DESC LIMIT 30").bind(me.uuid).all();
  const blocked=await db.prepare("SELECT p.uuid,p.username FROM breezy_blocks b JOIN breezy_players p ON p.uuid=b.blocked_uuid WHERE b.player_uuid=? ORDER BY p.username").bind(me.uuid).all();
  return json({friends:friends.results||[],incoming:incoming.results||[],outgoing:outgoing.results||[],blocked:blocked.results||[]});
 }
 if(request.method!=="POST")return json({error:"Method not allowed."},405);
 let body;try{body=await request.json()}catch{return json({error:"Invalid request."},400)}
 const action=String(body.action||""),target=String(body.uuid||"");
 if(!/^[a-f0-9]{32}$/.test(target)||target===me.uuid)return json({error:"Choose a valid player."},400);
 const exists=await db.prepare("SELECT uuid FROM breezy_players WHERE uuid=?").bind(target).first();if(!exists)return json({error:"Player not found. They need to sign in once first."},404);
 const blocked=await db.prepare("SELECT 1 FROM breezy_blocks WHERE (player_uuid=? AND blocked_uuid=?) OR (player_uuid=? AND blocked_uuid=?)").bind(me.uuid,target,target,me.uuid).first();
 if(blocked&&action!=="unblock")return json({error:"This player cannot be contacted."},403);
 if(action==="send"){
  const count=await db.prepare("SELECT COUNT(*) AS n FROM breezy_friend_requests WHERE sender_uuid=? AND created_at>? AND status='pending'").bind(me.uuid,now-86400).first();
  if(count.n>=20)return json({error:"Daily friend-request limit reached."},429);
  try{await db.prepare("INSERT INTO breezy_friend_requests(sender_uuid,receiver_uuid,created_at,status) VALUES(?,?,?,'pending')").bind(me.uuid,target,now).run()}catch{return json({error:"A request already exists or you are already friends."},409)}
  return json({ok:true});
 }
 if(action==="accept"){
  const req=await db.prepare("SELECT id FROM breezy_friend_requests WHERE sender_uuid=? AND receiver_uuid=? AND status='pending'").bind(target,me.uuid).first();if(!req)return json({error:"Request not found."},404);
  await db.batch([db.prepare("UPDATE breezy_friend_requests SET status='accepted' WHERE id=?").bind(req.id),db.prepare("INSERT OR IGNORE INTO breezy_friends(player_uuid,friend_uuid,created_at) VALUES(?,?,?)").bind(me.uuid,target,now),db.prepare("INSERT OR IGNORE INTO breezy_friends(player_uuid,friend_uuid,created_at) VALUES(?,?,?)").bind(target,me.uuid,now)]);
  return json({ok:true});
 }
 if(action==="decline"||action==="cancel"){await db.prepare("UPDATE breezy_friend_requests SET status='declined' WHERE sender_uuid=? AND receiver_uuid=? AND status='pending'").bind(action==="decline"?target:me.uuid,action==="decline"?me.uuid:target).run();return json({ok:true})}
 if(action==="remove"){await db.batch([db.prepare("DELETE FROM breezy_friends WHERE player_uuid=? AND friend_uuid=?").bind(me.uuid,target),db.prepare("DELETE FROM breezy_friends WHERE player_uuid=? AND friend_uuid=?").bind(target,me.uuid)]);return json({ok:true})}
 if(action==="block"){await db.batch([db.prepare("INSERT OR IGNORE INTO breezy_blocks(player_uuid,blocked_uuid,created_at) VALUES(?,?,?)").bind(me.uuid,target,now),db.prepare("DELETE FROM breezy_friends WHERE (player_uuid=? AND friend_uuid=?) OR (player_uuid=? AND friend_uuid=?)").bind(me.uuid,target,target,me.uuid),db.prepare("UPDATE breezy_friend_requests SET status='declined' WHERE (sender_uuid=? AND receiver_uuid=?) OR (sender_uuid=? AND receiver_uuid=?)").bind(me.uuid,target,target,me.uuid)]);return json({ok:true})}
 if(action==="unblock"){await db.prepare("DELETE FROM breezy_blocks WHERE player_uuid=? AND blocked_uuid=?").bind(me.uuid,target).run();return json({ok:true})}
 return json({error:"Unknown action."},400);
}