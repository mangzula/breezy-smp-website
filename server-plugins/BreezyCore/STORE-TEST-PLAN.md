# Store delivery staging checklist

Use PayPal Sandbox only. Do not enable live payments until the owner approves and end-to-end tests pass. Use a separate staging server and test account; back up plugin data first.

## Setup
- Build BreezyCore with Java 25 for Paper 1.21.11; verify actual server compatibility.
- Configure the store API base URL and secret token in the server's local config, never commit the token.
- Verify the website and server use the same delivery endpoint contract and catalog IDs.
- Link a test Minecraft account; verify its UUID on the website.

## Purchase matrix
- Each Mangcoin pack: correct quantity, correct account, one grant.
- Each crate key and bundle: correct virtual key counts; check /crate.
- Breeze, Gust, Storm: test monthly and permanent separately; check /rank.
- Monthly renewal extends an active rank by 30 days per unit.
- Permanent rank stays permanent after a monthly purchase.
- Test offline purchase, then join and check the balance, keys and rank.
- Verify no staff permission is granted by any paid rank.

## Failure and recovery
- Cancel or fail a sandbox payment: no delivery.
- Retry the same delivery ID: no duplicate grant.
- Restart after a local grant but before acknowledgement: retry must not duplicate.
- Disconnect the API or reject the token: no grant; check logs and retry after recovery.
- Unknown product, invalid UUID, invalid quantity and malformed ID: manual review, no grant.
- Back up and restore the ledger together with balances, keys and ranks; reconcile against the website before resuming delivery.

## Release gate
Record results for each case, inspect server logs and reconcile website orders with the local ledger. Rank perks and crate odds still need owner approval. Do not mark the integration production-ready until the full sandbox flow passes.
