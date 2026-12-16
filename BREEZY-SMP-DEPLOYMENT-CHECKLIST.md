# Breezy SMP deployment checklist

> Development reference only. The current JARs are not approved for the live server. Do not install them until the remaining systems and runtime tests are complete and the owner explicitly approves deployment.

## Plugin layout

Keep these plugins separate:

- BreezyLink — Minecraft account linking.
- BreezyCore — gameplay, Money, Mangcoins, auctions/orders, homes, friends, chat, custom tools, and website balance sync.
- BreezyStaff — independent staff roles, moderation, reports, and audit logs.
- BreezyStats — registered-player count and per-player playtime/kills/deaths.

BreezyCore does not require EssentialsX or Vault.

## Website bindings and secrets

Cloudflare Pages must have the existing BREEZY_STATS_KV KV binding available to the Pages Functions.

Configure secrets in the Pages project settings (never commit them):

- BREEZY_STORE_TOKEN — shared token used by BreezyCore for player balance sync and the verified Sandbox store queue.
- BREEZY_STATS_TOKEN — token used by BreezyStats for registered-player and gameplay-stat sync.

The default development website hostname is https://breezy-smp.pages.dev. Update the plugin URLs if the production hostname changes.

## Plugin configuration

### BreezyCore

- website.api-base-url: website origin, without an API path.
- website.store-token: same secret value as BREEZY_STORE_TOKEN.
- spawn-world: main-world name used for the 200-block spawn safe zone.
- Configure sale prices before enabling the sell command.

### BreezyStats

- stats-url: full URL ending in /api/server/registered-stats.
- stats-token: same secret value as BREEZY_STATS_TOKEN.
- refresh-minutes: default 10.

### BreezyStaff

- Set verified Owner and Co-Owner UUIDs in its own config.yml.
- The server console can bootstrap roles with /staffrole <player> <role>.
- Staff roles and data remain independent of BreezyCore.

## Before any live deployment

- Finish the remaining Mango Shovel treasure rewards, crate loot tables, custom recipes, and daily reward tables.
- Finish website staff applications, report dashboard, notifications, and punishment appeals.
- Complete runtime testing on a separate test server.
- Confirm the production website bindings and secrets.
- Obtain explicit approval before installing JARs or restarting the public server.
