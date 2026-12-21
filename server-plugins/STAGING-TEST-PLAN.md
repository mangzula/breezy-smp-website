# Breezy SMP staging test plan

Target runtime: Paper 1.21.11 on Java 25. Build toolchain: Gradle 9.2.1, plugin bytecode target Java 21.

This is a staging-only checklist. Do not install these development JARs on the production server until the checks below pass and the related pull requests are approved.

## 1. Startup and persistence

- Start a clean Paper 1.21.11 staging server on Java 25.
- Confirm BreezyCore and BreezyStaff enable without errors or missing dependencies.
- Confirm the plugins create their data files and keep their storage separate.
- Restart the server and verify balances, listings, orders, homes, friends, settings, staff roles, reports, and audit records persist.
- Confirm disabling/re-enabling either plugin does not reset the other plugin's data.

## 2. Economy

- Confirm a new player starts with $0 and 0 Mangcoins.
- Check /money, /pay, /baltop, /transactions, and the earned-money guard.
- Confirm /withdraw is unavailable.
- Confirm /pay has no configured cap and no tax.
- Verify /sell only accepts materials with an explicitly configured price; do not add unapproved prices.
- Confirm money is not removed on death.

## 3. Auction house and buy orders

- Open /ah and /orders and verify both menus render for empty and populated data.
- Test search, refresh, pagination, item previews, and confirmation screens.
- Test listing creation, self-cancellation, offline seller handling, expiry, and item return.
- Test buy-order creation and fulfillment charging at fulfillment time rather than reserving funds at creation.
- Confirm spawners cannot be sold, auctioned, or used in buy orders.
- Confirm menu clicks and drags cannot move or duplicate displayed items.

## 4. Friends and settings

- Test friend requests, accept/decline, removal confirmation, online/offline friend lists, and UUID-backed persistence.
- Confirm Friends and Settings menus block both clicks and drag transfers that could move displayed items.
- Test friend join/request notifications and each notification/privacy toggle.
- Test Chat, Notifications, Privacy, and Scoreboard settings categories.
- Restart and confirm all settings remain saved.
- Verify private-message and incoming-TPA/payment privacy settings are respected.

## 5. Homes, teleportation, and world rules

- Verify the default home limit and home restrictions in the spawn safe zone.
- Test the teleport delay and cancellation on movement/damage.
- Confirm combat-tagged players cannot teleport during the tag window.
- Verify PvP is disabled in the 200-block spawn safe zone and enabled outside it.
- Test block break/place protection, explosion boundaries, and custom-tool area effects at the safe-zone edge.
- Verify the configured world borders and difficulty/game rules in all dimensions.
- On the Paper host, verify piston duplication is disabled and the Nether roof remains accessible.

## 6. Custom utility tools

- Open `/mangshop` and verify all seven gear prices match the configured Mangcoin prices.
- Test purchases with sufficient and insufficient Mangcoins and a full inventory; verify balance and item delivery.
- Verify purchased gear can be listed on `/ah` and cannot be crafted.

- Verify current utility-tool identity and 24-hour expiry; defer the future max-netherite exception until that set is defined.
- Test the Mango Hoe's right-click farming behavior without allowing it to bypass spawn protection.
- Test the Mango Shovel's independent treasure chances only on eligible natural terrain.
- Confirm player-placed eligible blocks are excluded, including after chunk unload/reload and server restart.
- Verify treasure chest loot is configurable and the finder-only access rule works.
- Test connected-log behavior and 3x3 mining without affecting protected blocks.

## 7. BreezyStaff

- Verify role assignment, permission checks, and hierarchy protection.
- Confirm lower-ranked staff cannot moderate equal- or higher-ranked staff.
- Test staff chat, vanish, moderation actions, report submission, and audit logging.
- Open /reports, review report details, and test the close-confirmation flow.
- Confirm report list, detail, and close-confirmation inventories block both clicks and drag transfers.
- Confirm report evidence includes only the configured public-chat context and does not collect private messages.
- Verify staff portal role sync, report assignment/investigation/resolution sync, ban appeal approval application, and acknowledgement retries.
- Simulate a local save failure and verify approved appeals/reports are not acknowledged until the decision is durably saved.
- Confirm only Owner/Co-Owner can view the combined audit log.

## 8. Website and store

- Apply D1 migrations 0002 and 0003 only after the dependent PRs are approved, then apply 0004_player_economy.sql to the same BREEZY_LINK_DB.
- Configure the private store and staff sync tokens in Cloudflare and the matching plugin configs. Never commit tokens.
- Verify BreezyLink login and checkout account binding.
- Verify BreezyCore player economy batches are accepted by POST /api/server/player-data and stored in D1; reject malformed UUIDs, usernames, Money values, and Mangcoin balances.
- Keep PayPal in Sandbox; verify capture, idempotent delivery queueing, plugin polling, local durable grant records, and acknowledgement retries.
- Verify unsupported rank products appear in the Admin manual-review queue and are not auto-granted.
- Test appeal submission/history and staff report workflows with accounts at each role level.
- Confirm public users cannot access staff-only APIs or data.

## 9. Release gate

- No production installation until the full staging checklist passes.
- No PayPal Live payments without explicit approval.
- /shop is canceled; it is not a release requirement.
- Daily rewards are implemented with Money and items, but disabled pending approval. The schedule, reset, streak length, and exact reward values still need final values.
- Crate names and base prices are fixed: Combat Crate ($2.99), Elite Crate ($5.99), and Breeze Crate ($7.99). Keys come from gameplay and the store and are non-tradable; the three crates are at spawn, with no opening animation, duplicates allowed, no rare Mango/Breeze tools, and rare-win messages only to the winner. Exact gameplay key sources, reward pools, and odds still need approval.
- Custom Mango/Breeze gear is not craftable. Players obtain it only through /ah and /mangshop; do not add crafting recipes.
- The `/sell` price table still needs exact values.
- Store bundle compositions are fixed: Combat (3 Combat + 1 Elite), Elite (3 Elite + 2 Breeze), and Ultimate (5 Combat + 3 Elite + 2 Breeze); bundle prices still need approval.
- Rank permission/expiry rules still need exact values; do not invent any of these remaining values.
