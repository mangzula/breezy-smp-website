# Breezy SMP server plugins

Java source workspace for the Paper server plugins. The website remains in the Cloudflare Pages project; these modules are built separately and are not deployed by Cloudflare.

## Build target
- Server: Paper 1.21.11
- Build/runtime JDK: Java 25
- Plugin bytecode: Java 21 (`--release 21`) for Paper compatibility
- Gradle: 9.2.1

## BreezyCore

Current release candidate: **0.1.50**.
Native Money economy and core gameplay systems. It does not depend on EssentialsX or Vault for economy.

Implemented source foundations include:
- Money balances persisted by Minecraft UUID; new players start at $0.
- `/money`, `/pay`, `/baltop`, `/sell all`, and `/transactions`.
- `/ah` listings and `/orders` buy orders with persistence and confirmation flows.
- Homes, spawn, teleport requests, friends, settings, private messages, and ignore controls.
- Mangcoins and the Mango/Breeze custom tool foundations.
- Website player-data sync and Breezy+ subscription sync.

Money spending is gated on the player having earned Money. The earned flag is persisted separately from the balance, so receiving a payment alone does not unlock spending.

## BreezyDeliveries
Independent website store-delivery queue client. Polls the authenticated `/api/store/deliveries` endpoint, leases pending deliveries, maps products and delegates currency/rank/test-key grants to BreezyCore's economy API on the server thread, and acknowledges only final statuses. The Core-side delivery ID ledger is durable and prevents duplicate grants if an acknowledgement fails.

Configure `breezy_store_token` as a server environment variable (preferred), or set `delivery-token` in `plugins/BreezyDeliveries/config.yml`. The plugin depends on BreezyCore and has `/breezydeliveries status|poll` for diagnostics. Operators can use `/breezydeliveries requeue <deliveryId>` to move a reviewed delivery back to PENDING after resolving its cause. Keep the token secret; never commit it.

## Java pause-menu Settings button

The `datapacks/BreezyPauseSettings` data pack adds one Java Edition 1.21.11 pause-menu button named **Breezy SMP**. It opens the native Breezy Settings dialog directly, with Chat, Notifications, PvP, Visuals, Privacy, and Scoreboard categories. Category actions call BreezyCore's `/settings` command. Install `BreezyPauseSettings-1.21.11.zip` into the active world's `datapacks` folder and run `/reload` (or restart). This is Java-only; Bedrock players continue to use `/settings`.

## BreezyStaff
Independent staff role, moderation, reports, and audit storage. It does not store role data in BreezyCore. Configured roles include Owner, Co-Owner, Admin, Moderator, Helper, and Member.

## Store delivery boundary
- BreezyDeliveries uses the authenticated `/api/store/deliveries` queue and acknowledgement endpoint.
- Mangcoin catalog products have explicit server-side grant mappings and a durable local delivery ledger.
- Permanent Breeze/Gust/Storm store ranks use BreezyCore's store-rank entitlement path; they are separate from BreezyStaff roles and never grant staff permissions.
- The authenticated website queue/ack endpoints and D1 migration are present on `main`. Confirm migration `0002_store_deliveries.sql` has been applied to `BREEZY_LINK_DB`, and configure the Cloudflare secret `BREEZY_STORE_DELIVERY_TOKEN` before delivery can work.
- PayPal remains Sandbox-only. Do not enable Live payments.

## Release status
This is a development build, not a live-server release. The CI workflow compiles and packages all three plugin JARs, but a successful compile is not proof of runtime compatibility. Before installation, test on a staging Paper 1.21.11 / Java 25 server, verify persistence across restarts, audit all permission paths, and complete the Sandbox delivery tests. Do not install these builds on the live server yet.

Daily and Weekly Rewards commands are intentionally not registered. The `/shop` design and implementation remain deferred until the other systems are complete.
