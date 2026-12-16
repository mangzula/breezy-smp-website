# BreezyCore (development)

Paper 1.21.11 plugin targeting Java 21. BreezyCore owns gameplay systems and its own data files; it does not depend on EssentialsX or Vault.

## Current commands

- `/money`, `/pay <player> <amount>`, `/baltop`
- `/sell all` (only materials with prices configured in `config.yml`)
- `/transactions`
- `/ah` and `/orders`
- `/mangcoins`
- `/sethome`, `/home`, `/delhome`, `/spawn`, `/tpa`, `/tpaccept`, `/tpdeny`
- `/friend`, `/settings`, `/msg`, `/reply`, `/ignore`, `/msgtoggle`
- Development/admin grant command: `/breezygive <online-player> <mangopickaxe|mangoaxe|mangohoe|breezesword|breezespear|breezetotem>` (console or `breezycore.admin`)

## Implemented custom tool foundations

- Mango Pickaxe: 3×3 mining.
- Mango Axe: connected-log vein mining, with a 256-log and 16-block guardrail.
- Mango Hoe: right-click 3×3 mature crop harvesting, replanting from inventory drops, and auto-tilling.
- Breeze Sword: F-key Frost Trap with 3-second freeze effect, 5-second Slowness after release, and 5-minute cooldown.
- Breeze Spear: F-key Wind Surge knockback, Speed II for 5 seconds, and 3-minute cooldown.
- Breeze Totem: Wind Warden knockback when the totem activates; it is consumed on use and does not expire.
- Issued custom tools carry a 24-hour expiry marker. Online inventories and dropped items are checked every 30 seconds; using an expired tool also removes it.

## Configuration

- Tune Breeze ability range and knockback under `abilities` in `config.yml`, including Wind Warden range and knockback.

- Set item sale prices under `sell-prices` using Bukkit Material names.
- Configure the store API base URL and secret token under `website`; never commit a real token.
- The same server token authenticates player balance sync and store queue polling. The account dashboard reads only the signed-in player’s own Money, Mangcoin, playtime, kills, and deaths snapshots. BreezyStats remains a separate plugin and sends the gameplay stats.
- Store polling only accepts verified orders from the authenticated website queue. The website checkout remains Sandbox-only.

## Build

From the repository root:

```sh
gradle -p breezy-smp-netlify-sandbox-build/breezy-core-plugin build
```

This is an active development build, not a complete production release. Remaining tools, crates, custom recipes, daily rewards, and full runtime testing are not finished.
