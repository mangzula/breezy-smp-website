import {getPlayer,ensureCommunity,json} from "../../_lib/community.js";
export async function onRequestPost({request,env}){
 const me=await getPlayer(request,env);if(!me)return json({error:"Sign in first."},401);
 const db=env.BREEZY_LINK_DB;await ensureCommunity(db);
 let body;try{body=await request.json()}catch{return json({error:"Invalid request."},400)}
 const id=Number(body.messageId),reason=String(body.reason||"").trim().slice(0,200);
 if(!Number.isSafeInteger(id)||id<1||!reason)return json({error:"Choose a message and a reason."},400);
 const msg=await db.prepare("SELECT id,player_uuid FROM breezy_chat_messages WHERE id=?").bind(id).first();
 if(!msg||msg.player_uuid===me.uuid)return json({error:"That message cannot be reported."},404);
 const prior=await db.prepare("SELECT id FROM breezy_chat_reports WHERE reporter_uuid=? AND message_id=?").bind(me.uuid,id).first();
 if(prior)return json({error:"You already reported this message."},409);
 await db.prepare("INSERT INTO breezy_chat_reports(reporter_uuid,message_id,reason,created_at) VALUES(?,?,?,?)").bind(me.uuid,id,reason,Math.floor(Date.now()/1000)).run();
 return json({ok:true,message:"Report sent for moderator review."});
}