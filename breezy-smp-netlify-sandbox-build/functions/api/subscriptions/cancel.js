import { json } from "../../_shared/link-account.js";

export async function onRequestPost() {
  return json({ error: "Breezy+ recurring subscriptions have been discontinued. If you had an existing PayPal agreement, manage its cancellation directly in PayPal." }, 410);
}
