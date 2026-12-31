import { json } from "../../_shared/paypal.js";

export async function onRequestPost() {
  return json({ received: false, ignored: true, reason: "Breezy+ recurring subscriptions have been discontinued." }, 410);
}
