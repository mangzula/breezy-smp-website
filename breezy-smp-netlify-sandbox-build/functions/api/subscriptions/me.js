import { json } from "../../_shared/link-account.js";

export async function onRequestGet() {
  return json({ subscription: null, discontinued: true });
}
