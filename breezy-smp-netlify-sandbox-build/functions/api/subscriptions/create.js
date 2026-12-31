import { json } from "../../_shared/link-account.js";

export async function onRequestPost() {
  return json({ error: "Breezy+ recurring subscriptions have been discontinued. Permanent ranks and Mangcoin home upgrades remain available." }, 410);
}
