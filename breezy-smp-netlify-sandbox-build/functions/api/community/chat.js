import {getPlayer,ensureCommunity,json} from "../../_lib/community.js";
export async function onRequest({request,env}){
 const me=await getPlayer(request,env);if(!me)return json({error:"Sign in first."},401);
 const db=env.BREEZY_LINK_DB;await ensureCommunity(db);const now=Math.floor(Date.now()/1000);
 await db.prepare("INSERT INTO breezy_players(uuid,username,updated_at) VALUES(?,?,?) ON CONFLICT(uuid) DO UPDATE SET username=excluded.username,updated_at=excluded.updated_at").bind(me.uuid,me.username,now).run();
 if(request.method==="GET"){
  const rows=await db.prepare("SELECT m.id,m.player_uuid AS uuid,m.username,m.message,m.created_at FROM breezy_chat_messages m WHERE NOT EXISTS (SELECT 1 FROM breezy_blocks b WHERE (b.player_uuid=? AND b.blocked_uuid=m.player_uuid) OR (b.player_uuid=m.player_uuid AND b.blocked_uuid=?)) ORDER BY m.id DESC LIMIT 50").bind(me.uuid,me.uuid).all();
  return json({messages:(rows.results||[]).reverse()});
 }
 if(request.method!=="POST")return json({error:"Method not allowed."},405);
 let body;try{body=await request.json()}catch{return json({error:"Invalid request."},400)}
 const message=String(body.message||"").trim();
 if(message.length<1||message.length>300)return json({error:"Messages must be 1–300 characters."},400);
 const recent=await db.prepare("SELECT COUNT(*) AS n FROM breezy_chat_messages WHERE player_uuid=? AND created_at>?").bind(me.uuid,now-60).first();
 if(recent.n>=5)return json({error:"Slow down — you can send 5 messages per minute."},429);
 const result=await db.prepare("INSERT INTO breezy_chat_messages(player_uuid,username,message,created_at) VALUES(?,?,?,?)").bind(me.uuid,me.username,message,now).run();
 return json({ok:true,id:result.meta?.last_row_id});
}