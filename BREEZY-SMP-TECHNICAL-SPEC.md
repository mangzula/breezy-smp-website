# Breezy SMP — Technical Specification

Status: design decisions confirmed; implementation in progress.
Target platform: Paper 1.21.11, Java 21.
Repository: `mangzula/breezy-smp-website`.

## Component boundaries

- **BreezyCore** — native Money economy, Mangcoins, homes, friends, player settings, auction house, buy orders, sell system, custom tools, crates, fixed custom crafting recipes, daily rewards, scoreboard/TAB integration, gameplay rules and server-facing website API.
- **BreezyStaff** — independent role/permission store, moderation commands, staff chat/vanish, audit logs, reports and staff-facing website workflows. It must remain operational if BreezyCore is disabled.
- **BreezyLink** — existing one-time Minecraft account-linking plugin. Keep separate and do not overwrite.
- **BreezyStats** — existing statistics plugin. Keep separate and do not overwrite.

BreezyCore and BreezyStaff must not share a permission database. Website/server communication should use authenticated, least-privilege requests; secrets belong in environment/config files and never in Git.

## Implementation status (development branch)

Builds are automated with GitHub Actions and target Java 21 / Paper 1.21.11. The current BreezyCore and BreezyStaff development artifacts have compiled successfully; they are not a production-ready release.

### Implemented foundations

- BreezyCore native Money balances, /money, /pay, /baltop, configurable /sell all, and player transaction history.
- Persistent /ah listings with 24-hour expiry, item search, purchase confirmation, cancellation, offline seller credit, and expired-item return.
- Persistent /orders with 24-hour expiry, unreserved buyer funds, fulfillment-time balance checks, and offline item delivery.
- Persistent Mangcoin balances and active-minute earning with 10-minute movement-based AFK detection.
- Three-home limit, home setting/deletion/teleport, spawn teleport, TPA requests/acceptance/denial, 3-second teleport delays, and combat-tag checks.
- 20-second PvP combat tagging, spawn-radius PvP and explosion protection, combat-logout death handling, and confirmed world gamerules/borders.
- Scoreboard with Money, Mangcoins, online count, and ping.
- Friends, friend join/leave alerts, private messages, ignore lists, PM toggle, and a settings GUI.
- BreezyStaff independent role/user storage, staff chat, vanish, role assignment, bans/unbans, kicks, warnings, mutes/unmutes, freeze, inventory inspection, staff teleport, reports, report inbox/closure, audit logs, and hiding plugin/version commands from regular players.

### Still to build or finish

- Mango Pickaxe 3x3 mining, Mango Axe connected-log vein mining, Mango Hoe right-click 3x3 crop harvesting/auto-tilling, Breeze Sword Frost Trap, Breeze Spear Wind Surge, and non-expiring Breeze Totem Wind Warden foundations are implemented with item IDs and 24-hour expiry. Breeze ability ranges/knockback are configurable. Remaining Mango/Breeze tools and Mangcoin shop catalog/prices are still to build.
- Three fixed crate loot tables, physical key handling, odds display, and crate opening.
- Fixed custom crafting recipes and in-game recipe viewer.
- Daily rewards and streak reward tables.
- TAB role display integration.
- Website API integration for verified account balances, stats/playtime, notifications, staff applications, and punishment appeals. Sandbox store queue and idempotent Mangcoin-pack delivery are now implemented in code; the Cloudflare token/binding still needs configuration and end-to-end testing. Unmapped rank products are sent to manual review rather than receiving invented perks.
- Additional runtime testing and review of edge cases before any live installation. Tool vein-mining has a 256-log processing cap and a 16-block radius guardrail.
- Server-side Paper configuration for settings that cannot be safely controlled by a plugin alone (including TNT duplication policy and Nether roof behavior).

## Confirmed economy

- New server starts players at $0.
- Native Money implementation; no EssentialsX or Vault dependency.
- `/sell` sells eligible items using configured server prices; bulk-sell supported.
- `/ah`: seller chooses price; listings last 24 hours; no listing fee; seller may cancel and receive the item; expired listings return the item; offline sellers remain visible; item-name search; purchase confirmation; proceeds go directly to seller.
- `/orders`: buy orders last 24 hours; buyer funds are not reserved at creation and are charged only at fulfillment; insufficient funds must be checked at fulfillment.
- `/pay`: unlimited, 0% tax. Offline-payment behavior remains to be finalized.
- `/withdraw` disabled. `/baltop` public. Money is not lost on death.
- Mangcoins: 1 per 10 active minutes; AFK after 10 minutes without movement; no transfers, no loss on death, no leaderboard; shown on scoreboard; no rare-tool purchase announcements. Macros/autoclickers are prohibited.

## Confirmed player systems

- Default Member homes: 3; no extra homes purchasable with Money.
- Homes cannot be set in spawn/safe zones.
- Home teleport blocked in combat; 3-second teleport delay.
- Friends enabled; join/leave alerts configurable; `/settings` GUI enabled.
- `/tpa` and `/spawn` enabled; TPA request expires after 60 seconds; `/back` after death disabled.
- Global chat, `/msg`, `/ignore` enabled; ignore list unlimited; private messages can be toggled; staff messages do not bypass ignore; 5-second chat cooldown.
- No public `/warp`, personal vaults, container locks, custom chat colors, custom nicknames, or separate resource world.
- No automatic join/quit/first-join messages.
- Custom crafting enabled with fixed recipes built into BreezyCore and an in-game recipe viewer.
- Daily rewards grant Money and items; streaks increase rewards.
- Three crate types at spawn; physical keys earned through gameplay and store; keys non-transferable; no opening animation; duplicate rewards allowed; crate rewards exclude Mango/Breeze tools; crate odds visible; rewards are not staff-editable; rare reward message is private to winner.
- No scheduled server-wide events. Manually hosted events may reward Money and Mangcoins.

## Confirmed world and combat rules

- PvP enabled outside protected spawn; no land claims.
- Death drops all inventory; keepInventory disabled in every world; no Money or Mangcoin loss on death.
- Combat logout counts as death.
- Overworld border: 50,000 × 50,000 blocks. Nether and End use the same configured border size.
- Spawn safe-zone radius: 200 blocks.
- Combat tag: 20 seconds after last PvP hit; teleport commands blocked during combat.
- Difficulty Hard; natural health regeneration enabled.
- Elytra, End Crystal PvP, Respawn Anchor PvP, Nether roof building, and Withers allowed.
- TNT duplication disabled; phantoms enabled; sleep cannot skip night.

## Confirmed scoreboard and website

- Scoreboard: Money, online player count, player ping, Mangcoins; no TPS.
- TAB: staff roles shown; player ping hidden.
- Website: live status/player count; account Money and Mangcoin balances; stats/playtime; public player profiles and leaderboard; secure verified Minecraft account relinking; notifications for reports, appeals, and account activity. No website inventory viewer.
- Auction-house and transaction-history features must be reflected in player account views where appropriate.

## BreezyStaff roles and moderation

- Owner and Co-Owner are the highest roles; Co-Owner has full permissions.
- Admin: ban/unban. Moderator: mute/kick. Helper: answer reports/warn.
- All staff actions logged; private staff chat and vanish enabled.
- Staff applications handled through website.
- Temporary and permanent bans; warnings never expire.
- Website punishment appeals and report dashboard.
- Staff can freeze players, inspect inventories, and teleport to players.
- Player `/report` enabled.

## Custom tools

All Mango and Breeze tools are droppable/tradable/sellable (not soulbound). All expire after 24 hours except Breeze Totem, which is consumed when popped and has no expiry. Netherite shop gear is permanent.

- Breeze Sword: Unbreaking III, Sharpness V; Frost Trap freezes target in ice for 3 seconds, then Slowness for 5 seconds; F ability; 5-minute cooldown.
- Breeze Spear: Unbreaking III, Sharpness V; Wind Surge knocks targets back and grants wielder Speed II for 5 seconds; F ability; 3-minute cooldown.
- Breeze Totem: Unbreaking III, Curse of Vanishing; Wind Warden triggers on pop, pushes nearby players back 20 blocks and up 5 blocks; consumed; no cooldown.
- Mango Hoe: Efficiency V, Unbreaking III, Fortune III; right-click Advanced Farming; 3×3 auto-till, harvest mature crops, and replant from inventory; 3-minute cooldown proposed.
- Mango Shovel: Efficiency VI, Unbreaking III, Fortune III; passive Treasure Finder only on natural terrain: Diamond 2%, Gold 5%, Emerald 3%, hidden treasure chest 1% per eligible dig; no cooldown.
- Mango Axe: Efficiency V, Unbreaking III, Silk Touch; passive whole-tree vein mine; no cooldown.
- Mango Pickaxe: Efficiency V, Fortune III, Unbreaking III; always-on 3×3 mining; main-hand attributes 5 attack damage and 1.2 attack speed; no cooldown.
- Tool targeting, safe block lists, anti-abuse limits, exact crate names, and detailed recipe/reward tables remain implementation configuration items.

## Build and deployment constraints

- Do not add EssentialsX or Vault.
- Do not modify or replace the existing BreezyLink or BreezyStats source.
- Do not install plugins, restart the live server, or change server settings without explicit approval.
- Keep payment processing in Sandbox; live payment activation is not part of this implementation.
- Build/test artifacts and configuration templates may be committed; real credentials must not be committed.
