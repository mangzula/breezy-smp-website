# Breezy SMP Official Website

This is the production website source for Breezy SMP, deployed with **Cloudflare Pages**. The site includes Home, Store, Ranks, Crates, and Community pages, responsive navigation, server status, registered-player stats, and PayPal **Sandbox-only** checkout.

## Cloudflare Pages project settings

Keep the existing Cloudflare Pages project and the `breezysmp.net` custom domain. Do not create a second production project or change DNS for this release.

Configure the Pages project with:

- **Production branch:** `main`
- **Root / base directory:** `breezy-smp-netlify-sandbox-build`
- **Build command:** `npm run build`
- **Build output directory:** `public`
- **Functions:** Cloudflare Pages Functions in the `functions/` directory, alongside `public/`

The `netlify/` directory is retained for legacy reference and compatibility only. Production API routes are implemented under `functions/api/`.

## Cloudflare bindings and environment variables

Configure these in the existing Pages project's Settings → Functions → Bindings, for both Production and Preview as appropriate.

### Database binding

- Binding name `BREEZY_LINK_DB` → the existing Cloudflare D1 database used by BreezyLink and the player hub. The auth and community APIs use this database for web sessions, player profiles, friends, chat, reports, and private messages. Back it up before schema changes.

### KV namespace bindings

- Binding name `BREEZY_STATS_KV` → the existing `BREEZY_STATS` namespace.
- Binding name `BREEZY_PAYPAL_KV` → a dedicated KV namespace for Sandbox order records and verified webhook event records.

Do not point the PayPal order binding at the stats namespace.

### Variables and secrets

- `BREEZY_STATS_TOKEN`: secret shared with the BreezyStats Paper plugin. Never commit the value to Git.
- `PAYPAL_ENVIRONMENT`: set to `sandbox`.
- `PAYPAL_CLIENT_ID`: PayPal Sandbox app client ID (not secret).
- `PAYPAL_CLIENT_SECRET`: PayPal Sandbox app secret; store as a Cloudflare secret.
- `PAYPAL_WEBHOOK_ID`: optional Sandbox webhook ID, if webhook verification is configured.
- `PAYPAL_MERCHANT_ID`: optional expected Sandbox merchant ID for extra capture verification.
- `BREEZY_STORE_DELIVERY_TOKEN`: high-entropy server-only bearer token shared with the BreezyCore server process. Never expose it to browser code or commit it.

The code intentionally targets PayPal's Sandbox API and refuses non-Sandbox environments. Do not enable Live payments as part of this launch.

## API routes

Cloudflare Pages Functions provide:

- `GET /api/auth/me`, `POST /api/auth/login`, `POST /api/auth/logout`: secure BreezyLink code exchange and HttpOnly web sessions.
- `/api/community/*`: authenticated player hub APIs for profiles, friends, blocks, community chat, private messages, and message reports. These use `BREEZY_LINK_DB`.
- `GET /api/server/status`: live public Minecraft status for `breezysmp.net`.
- `GET /api/server/registered-stats`: public registered-player total.
- `POST /api/server/registered-stats`: authenticated stats update using `x-breezy-stats-token`.
- `POST /api/server/player-data`: authenticated batch sync of Minecraft UUID, username, Money, and Mangcoins using `BREEZY_STORE_DELIVERY_TOKEN`.
- `GET /api/paypal/config`: exposes only the Sandbox client ID and currency.
- `POST /api/paypal/create-order`: requires an active BreezyLink session, resolves the Minecraft account server-side, validates product IDs/prices, then creates a Sandbox order.
- `POST /api/paypal/capture-order`: verifies the completed Sandbox capture against the stored order and inserts idempotent delivery rows into D1.
- `GET /api/store/deliveries`: authenticated server-only polling endpoint; leases pending rows for 90 seconds.
- `POST /api/store/deliveries/ack`: authenticated server-only acknowledgement after the plugin commits a delivery locally.
- `POST /api/paypal/webhook`: verifies PayPal Sandbox webhook signatures.

The browser never supplies authoritative prices. The server-side product catalog controls item IDs and prices. Crate keys and bundles are excluded from the checkout catalog until the real loot tables and exact odds are verified.

## Store delivery queue setup (not yet end-to-end)

The existing `BREEZY_LINK_DB` D1 database also stores the delivery queue. Before testing a verified Sandbox capture, apply:

```bash
npx wrangler d1 execute <actual-D1-database-name> --remote --file=./migrations/0002_store_deliveries.sql
```

Run the command from the Pages base directory, replacing the placeholder with the actual D1 database name shown in Cloudflare. Confirm it is the same database used by BreezyLink; `BREEZY_LINK_DB` is the Pages binding name and may differ from the D1 database name. The SQL migration is in `migrations/0002_store_deliveries.sql`.

Set `BREEZY_STORE_DELIVERY_TOKEN` as a Cloudflare Pages secret and configure the exact same high-entropy value only in the private BreezyCore server config. The website poll endpoint leases up to 50 rows for 90 seconds; a failed plugin process can retry after the lease expires. The plugin must acknowledge only after its durable local transaction commits. Stable delivery IDs are unique in D1 so capture retries cannot enqueue duplicate rows.

PR #6 contains the BreezyCore client for this protocol: it polls the queue, validates an explicit product allowlist, grants Mangcoin products through a durable local idempotency ledger, and acknowledges only after the local commit. Automatic delivery still requires PR #3 and PR #6 to be merged in dependency order, migration 0002 applied, the shared server-only token configured, and end-to-end Sandbox staging tests. The five mapped Mangcoin products are auto-granted; rank products remain manual review until exact permission/expiry rules are approved. Crate keys and bundles stay excluded until their reward pools and odds are finalized.

## BreezyStaff appeals and staff portal

The private staff portal uses the existing BreezyLink session and the independent BreezyStaff role database. Apply `migrations/0003_staff_portal.sql` to the same `BREEZY_LINK_DB` D1 database after the store-delivery migration.

Configure `BREEZY_STAFF_SYNC_TOKEN` as a Cloudflare Pages secret and set the exact same high-entropy value in the private BreezyStaff plugin config at `website.staff-token`. Keep it out of Git and browser code. BreezyStaff syncs staff roles, bans, reports, and audit entries to the portal; approved ban appeals and web-closed reports are polled back and applied only when the local punishment/report IDs match.

The public `/appeals.html` page requires a linked Minecraft account and supports appeal submission plus private status/history viewing. The private `/staff.html` dashboard checks staff role permissions on every API request: Helpers and above can review, assign, investigate, and resolve reports; Admins and above can review appeals and manual store deliveries; only Owner/Co-Owner can view the combined audit log. There is no public staff application form; staff are selected directly by management. Do not publish or share the staff sync token.

## Player economy sync

BreezyCore periodically sends batches of up to 200 player economy records to POST /api/server/player-data. The endpoint validates UUIDs, Java usernames, non-negative Money values, and Mangcoin balances, then upserts them into the private breezy_player_economy table. This data is stored in D1 and is not exposed through a public API.

After migrations 0002_store_deliveries.sql and 0003_staff_portal.sql have been applied, apply migrations/0004_player_economy.sql to the same BREEZY_LINK_DB database. The player-data endpoint uses the same server-only BREEZY_STORE_DELIVERY_TOKEN as the store delivery queue; keep it private in Cloudflare and BreezyCore config.

## BreezyStats setup

The registered-player endpoint stores only the total number of registered players and its update timestamp; it does not expose player names or UUIDs.

1. Set `BREEZY_STATS_TOKEN` as a Cloudflare Pages secret.
2. Set the same token in the BreezyStats Paper plugin's private server configuration. Do not commit it.
3. Confirm the `BREEZY_STATS_KV` binding points to the existing `BREEZY_STATS` namespace.
4. Confirm the `BREEZY_LINK_DB` D1 binding is still connected so BreezyLink sign-in and player hub sessions continue working.
5. Test `GET /api/server/registered-stats` and confirm it reports the existing count and `connected: true`.

The plugin should send updates to `POST /api/server/registered-stats` with the `x-breezy-stats-token` header. Never put the token in browser JavaScript.

## PayPal Sandbox safety

- Browser requests contain product IDs and quantities only.
- The backend validates the Minecraft Java username, cart, catalog prices, order reference, currency, exact total, and completed capture status.
- Capture retries use a stable `PayPal-Request-Id`.
- Verified Sandbox purchases are queued in D1 with stable capture/product delivery IDs. This is only the website-side queue: BreezyCore must still poll, validate the product allowlist, grant rewards transactionally/idempotently, and acknowledge after its local commit. Until that plugin work is complete and tested, do not advertise automatic delivery.
- Sandbox purchases do not charge real money.
- Keep Live checkout disabled until delivery is implemented, tested, and explicitly approved.

## Local checks

Use a current Node.js LTS release:

```bash
npm install
npm run check:cloudflare
npm run build
```

`npm run check:cloudflare` syntax-checks the browser app and every Cloudflare Pages Function. `npm run build` runs those checks plus the retained legacy Netlify function checks.

For local Pages runtime testing, use the Cloudflare Wrangler/Pages development workflow with the required local bindings and secrets. Do not use real production secrets in local files or commit `.dev.vars`.

## Release checklist

- Confirm the Pages production branch and base/output directories above.
- Confirm both KV bindings and all required secrets in the existing Pages project.
- Run `npm run build` successfully.
- Test the home/store/community pages on desktop and mobile.
- Test server status and registered stats endpoints.
- Confirm PayPal config reports `environment: sandbox`; do not perform a Live payment.
- Verify checkout cannot include crate products and that no purchase claims successful Minecraft delivery.
- Check the custom domain and HTTPS after deployment.

No DNS changes, new paid subscriptions, server restarts, or Live-payment changes are required for a website code update.
