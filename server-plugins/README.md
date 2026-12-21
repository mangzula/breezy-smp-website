# Breezy SMP server plugins

Java source workspace for the Paper server plugins. The website remains in the Cloudflare Pages project; these modules are built separately and are not deployed by Cloudflare.

## Build target
- Server: Paper 1.21.11
- Build/runtime JDK: Java 25
- Plugin bytecode: Java 21 (`--release 21`) for Paper compatibility
- Gradle: 9.2.1

## BreezyCore
Native Money economy and core gameplay systems. It does not depend on EssentialsX or Vault for economy.

Implemented source foundations include:
- Money balances persisted by Minecraft UUID; new players start at $0.
- `/money`, `/pay`, `/baltop`, `/sell all`, and `/transactions`.
- `/ah` listings and `/orders` buy orders with persistence and confirmation flows.
- Homes, spawn, teleport requests, friends, settings, private messages, and ignore controls.
- Mangcoins and Mango/Breeze tools: 3x3 Mango Pickaxe, connected-tree Mango Axe, 3x3 farming Mango Hoe, natural-terrain Mango Shovel Treasure Finder (independent per-dig rolls; no cooldown), Breeze Sword, Breeze Spear, and Breeze Totem.
- Breeze Sword and Spear cooldowns are configurable and persist across relogs/restarts (45s and 30s are provisional balance defaults for staging); the consumable Breeze Totem activates when popped without a separate cooldown. The 200-block spawn safe zone blocks building/breaking and custom-tool area effects. Player-placed terrain markers are stored compactly in chunk persistent data, avoiding a full YAML write on every block placement.
- Website player-data sync and a leased store-delivery client.

Money spending is gated on the player having earned Money. The earned flag is persisted separately from the balance, so receiving a payment alone does not unlock spending.

## BreezyStaff
Independent staff role, moderation, reports, and audit storage. It does not store role data in BreezyCore. Configured roles include Owner, Co-Owner, Admin, Moderator, Helper, and Member.

Available staff commands include /staffrole, /staffchat, /vanish, /ban, /unban, /kick, /warn, /mute, /unmute, /freeze, /invsee, /stafftp, /report, /reports [page], /reportclose, and /stafflogs [page]. Report submissions have a short anti-spam cooldown, are UUID-linked, and are written to the staff audit log. `/reports [page]` opens a paginated in-game review GUI with report details and a close-confirmation step. Closing a report notifies the reporter if they are online. The audit and report lists are paginated.

BreezyStaff can synchronize roles, bans, reports, and audit records with the private Cloudflare staff portal. It also polls approved ban appeals and website-closed reports, applying decisions on the server thread only when the local punishment/report identifier matches. Configure `website.api-base-url` and the private `website.staff-token` in BreezyStaff `config.yml`; the matching `BREEZY_STAFF_SYNC_TOKEN` must be configured as a Cloudflare Pages secret. Never commit or share the token. Apply the staff portal D1 migration after the store-delivery migration.

In-game moderation respects the staff role hierarchy: a staff member cannot moderate themselves or an equal/higher-ranked staff member. Trusted server-console moderation commands are also supported. Only Owner/Co-Owner currently have the wildcard permission needed to manage roles and view the full audit log. Add verified Owner and Co-Owner UUIDs to config.yml before relying on staff commands; those UUIDs are intentionally not guessed or prefilled.

## Store delivery boundary
- The plugin client uses the authenticated `/api/store/deliveries` queue and acknowledgement endpoint.
- Mangcoin catalog products have explicit server-side grant mappings and a durable local delivery ledger.
- Rank products are acknowledged as `NEEDS_MANUAL_REVIEW` until their exact permission groups and expiry behavior are approved and implemented. They are never silently granted as Mangcoins.
- The matching website endpoints and D1 migration are currently on the separate `store-verified-account-delivery` branch/PR. They must be reviewed and merged, and the D1 migration plus `BREEZY_STORE_DELIVERY_TOKEN` must be configured before delivery can work.
- PayPal remains Sandbox-only. Do not enable Live payments.

## Paper host configuration

Some rules are controlled by Paper itself rather than a plugin. Before launch on Paper 1.21.11, verify:

- `config/paper-global.yml`: keep `unsupported-settings.allow-piston-duplication: false` so TNT, carpet, and rail duplication remains disabled. Paper documents `false` as the default. <https://docs.papermc.io/paper/reference/global-configuration/>
- `config/paper-world-defaults.yml`: keep `environment.nether-ceiling-void-damage-height: disabled` so the Nether roof remains accessible/buildable. Paper documents `disabled` as the default. <https://github.com/PaperMC/docs/blob/main/src/config/paper/paper-world-defaults.yml>

The plugin cannot override these host-level settings; verify them on the actual server before launch.

## Release status
This is a development build, not a live-server release. The CI workflow compiles and packages both JARs, but a successful compile is not proof of runtime compatibility. Before installation, test on a staging Paper 1.21.11 / Java 25 server, verify persistence across restarts, audit all permission paths, and complete the Sandbox delivery tests. Do not install these builds on the live server yet.

The `/shop` design and implementation remain deferred until the other systems are complete.
