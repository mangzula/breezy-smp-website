# Breezy SMP Official Website — Netlify build

This is a redesigned, multi-page Breezy SMP website for the existing Netlify project and `breezysmp.net` domain. It keeps the current Netlify base-directory layout and includes generated Minecraft-style scenery, separate Home / Store / Ranks / Crates / Community pages, the product catalog, a cart, PayPal Sandbox checkout, and server-stat endpoints.

## Website features

- Separate navigation pages; the Store is its own tab/page, not a section buried below the homepage.
- Cinematic floating-castle scene with cropped scene art reused in feature panels.
- Mobile navigation and responsive layouts.
- Server IP copy buttons and Discord links.
- Live online-player count from the public Minecraft server status API for `breezysmp.net`.
- Registered-player total from the optional Paper plugin in `paper-plugin/`.
- Mangcoins, permanent and 30-day ranks, crate keys and key bundles.
- Crate key and bundle prices are displayed, but purchase buttons remain disabled until the actual live crate loot tables and drop percentages are verified. No rewards or odds are invented.
- Cart with server-side price validation.
- PayPal Sandbox-only order creation and capture verification. Live PayPal is not enabled.

## Netlify project settings

Keep the existing site, GitHub repository, and custom domain. Do not create a second Netlify site or change the current domain.

The ZIP keeps the same project folder name. If the repository remains nested, keep these settings:

- Base directory: `breezy-smp-netlify-sandbox-build`
- Build command: `npm run build`
- Publish directory: `public`
- Functions directory: `netlify/functions`

If deploying the contents of the folder as the repository root instead, use a blank base directory, `public` as publish directory, and `netlify/functions` as functions directory.

## Netlify environment variables

Keep the existing Sandbox credentials in Netlify. The functions accept either `PAYPAL_ENV` or `PAYPAL_ENVIRONMENT`, but the value must be `sandbox`.

Required for checkout:

- `PAYPAL_ENV` = `sandbox` (or keep `PAYPAL_ENVIRONMENT` = `sandbox`)
- `PAYPAL_CLIENT_ID` = the PayPal Sandbox Client ID
- `PAYPAL_CLIENT_SECRET` = the PayPal Sandbox Secret

Optional:

- `PAYPAL_WEBHOOK_ID` = the Sandbox webhook ID
- `PAYPAL_MERCHANT_ID` = expected Sandbox merchant ID for additional capture verification

Never put `PAYPAL_CLIENT_SECRET` in the website files, GitHub, chat, or screenshots. The PayPal Business account owner should manage these credentials. The site code is deliberately locked to PayPal Sandbox.

## Live online-player count

The `server-status` Netlify Function checks `https://api.mcsrvstat.us/3/breezysmp.net` and returns the current online count and server status. The upstream status service caches its results, so the displayed number may lag by a few minutes. If the server status provider is unavailable, the website displays `—` rather than inventing a count.

## Registered-player count (requires one-time server plugin setup)

A public Minecraft ping can report players currently online, but it cannot know how many unique players have ever joined. For that, this project includes a small Paper plugin in `paper-plugin/`.

The plugin reads `Bukkit.getOfflinePlayers().length` on the server thread and sends only that integer to the website. It does not send player names or UUIDs.

1. Have the server owner/admin set a long random value as the Netlify environment variable `BREEZY_STATS_TOKEN` (Functions scope).
2. In `paper-plugin/src/main/resources/config.yml`, set `stats-token` to the exact same value. Do not commit the real token to GitHub.
3. Build the plugin with Java 21 and Gradle from the `paper-plugin` directory: `gradle build`.
4. The plugin JAR will be created under `paper-plugin/build/libs/`. The server owner/admin can install it like any other Paper plugin and restart the server during an approved maintenance window.
5. After the plugin reports once, the website will show the registered-player total. Until then it deliberately displays `—` / `tracker not connected`, not a fake number.

The plugin syncs on startup, when a player joins, and every configured interval (10 minutes by default).

## Crate reward policy

The supplied project files did not include the live crate loot tables or drop percentages. The site therefore shows the confirmed key and bundle prices but keeps those products unavailable until the real contents and exact odds can be added. The server-side checkout catalog also excludes crate keys and bundles while sales are paused, so they cannot be purchased by bypassing the disabled buttons. Crate keys are separate cash-priced products and are not purchasable with Mangcoins.

## PayPal checkout behavior

- The browser sends product IDs and quantities only; the server owns all product names and prices.
- The backend validates the Minecraft Java username and cart before creating an order.
- Capture checks the PayPal order status, stored order reference, currency, exact total, and optional merchant ID.
- Capture retries use a stable `PayPal-Request-Id` header so PayPal can return the original capture response instead of creating duplicate capture actions. The previous Netlify Blobs lock check has been removed because stale locks could reject an otherwise valid capture.
- Verified Sandbox purchases are recorded with `deliveryStatus: NOT_CONNECTED` until a separate Minecraft delivery integration is implemented and tested.
- Account sign-in remains a clearly labeled future feature; the current website does not create or authenticate player accounts.
- Monthly ranks are one-time 30-day passes, not recurring subscriptions.

## Local development

1. Install Node.js LTS.
2. From the project root, run `npm install`.
3. Copy `.env.example` to `.env` and fill Sandbox credentials locally (never commit `.env`).
4. Run `npm run dev`.

No backups, paid upgrades, new subscriptions, or Live-payment changes are required for this rebuild.
