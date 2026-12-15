# BreezyLink

A separate Paper plugin for secure one-time Minecraft login to the Breezy SMP website.

Players run `/breezylink` to generate an 8-character code that expires after five minutes. The website consumes the code once and creates an HttpOnly, Secure browser session.

Configure `api-url` and `plugin-token` in the plugin config. The token must match the `BREEZY_LINK_PLUGIN_TOKEN` Cloudflare Pages secret. The Pages project also needs a D1 binding named `BREEZY_LINK_DB`.
