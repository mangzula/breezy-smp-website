# Breezy SMP release checklist

This checklist is intentionally separate from implementation. Do not deploy development builds to the live server.

## Pull-request order

1. **PR #3** — verified BreezyLink checkout and the idempotent store-delivery queue (base: `main`).
2. **PR #5** — Market, Friends, and Settings GUIs (base: `main`).
3. **PR #6** — expanded BreezyCore/BreezyStaff systems and server-side sync clients (base: PR #5).
4. **PR #9** — player appeals, staff portal, report workflow, audit view, and manual store-review queue (base: PR #3).

Keep all PRs in Draft until the code review, staging checks, and required configuration are ready. PR #9 requires the website delivery queue from PR #3 and the BreezyStaff sync client from PR #6.

## Cloudflare and D1

- Use the existing `BREEZY_LINK_DB` D1 database.
- Apply `migrations/0002_store_deliveries.sql` after PR #3 is merged.
- Apply `migrations/0003_staff_portal.sql` after PR #9 is merged.
- Apply `migrations/0004_player_economy.sql` after migrations 0002 and 0003 are applied; it adds private D1 storage for BreezyCore's Money/Mangcoin sync.
- Configure `BREEZY_STORE_DELIVERY_TOKEN` as a Cloudflare Pages secret and set the matching private value in BreezyCore `website.store-token`.
- Configure `BREEZY_STAFF_SYNC_TOKEN` as a Cloudflare Pages secret and set the matching private value in BreezyStaff `website.staff-token`.
- Never put either token in Git, public website JavaScript, screenshots, or Discord messages.
- Confirm the Cloudflare Pages project has the production D1 binding and the required PayPal Sandbox credentials.

## Server configuration

- Runtime: Paper 1.21.11 on Java 25.
- Install both BreezyCore and BreezyStaff JARs from the same successful workflow artifact.
- Set the Owner and Co-Owner UUID lists in BreezyStaff config; do not use usernames or guessed UUIDs.
- Keep PayPal in Sandbox. Do not enable Live payments without explicit approval.
- Verify Paper's host-level piston-duplication and Nether-ceiling settings on the actual server.
- Back up all plugin data files before installing or upgrading.

## Staging gate

- Use the full checklist in `STAGING-TEST-PLAN.md`.
- Verify plugin startup, persistence, market GUIs, friends/settings, economy, spawn protection, custom utility tools, staff roles, report workflow, appeal sync, and store delivery idempotency.
- Test store deliveries with Sandbox purchases only.
- Confirm rank products remain in manual review until exact rank permissions and expiry rules are approved.
- Confirm the website staff portal is inaccessible to non-staff accounts and each role sees only its permitted actions.

## Deferred until exact design values are approved

- Daily rewards are implemented with Money and items, but disabled pending approval; streaks increase rewards. Still finalize the schedule, reset, streak length, and exact reward values.
- Crate names and base prices are fixed: Combat Crate ($2.99), Elite Crate ($5.99), and Breeze Crate ($7.99). Keys come from gameplay and the store, are non-tradable, and crates are placed at spawn. There is no opening animation; duplicates are allowed; rare Mango/Breeze tools are excluded; rare-win messages go only to the winner. Still finalize exact gameplay key sources, reward pools, and odds.
- Custom Mango/Breeze gear is sold through `/mangshop` and can be listed on `/ah`. No custom gear crafting. Mangshop prices are configured (Hoe 40, Shovel 60, Axe 100, Pickaxe 125, Totem 150, Sword 175, Spear 200 Mangcoins); verify purchases in staging.
- /sell price table.
- Store bundle compositions are fixed: Combat (3 Combat + 1 Elite), Elite (3 Elite + 2 Breeze), and Ultimate (5 Combat + 3 Elite + 2 Breeze). Still finalize bundle prices and rank permission/expiry mapping.
- Final balance values for any provisional cooldown settings.
- `/shop` is canceled. Do not implement or require it for release.

Only after the staging gate passes should the production JARs, Cloudflare migrations/secrets, and store integration be enabled.

## Approved design decisions (2026-12-21)

- Paid rank home limits: Breeze 5, Gust 10, Storm 15; Member 3. Permanent rank purchases.
- Keep the seven-day daily reward draft and existing /sell prices and ability cooldowns. Daily reset is midnight UTC per existing draft; enable only after staging.
- Crates: improve reward quality and variety; finalize balanced reward tables and displayed odds before enabling sales. Keep custom Mango/Breeze tools out of crates.
- Free keys: support playtime, daily rewards, and server events. Exact schedules, key tiers, and event grant rules still need implementation and testing; do not claim these are live.
- Bundle pricing proposal (not yet approved): Combat $12.99, Elite $29.99, Ultimate $43.99. Individual totals are $14.96, $33.95, $48.90 respectively. Keep PayPal Sandbox.
- Rank permission perks beyond home limits remain unspecified. Never grant staff permissions to paid ranks. Permanent SKU must be the only rank duration offered in the store.
