# BreezyStaff (development)

Independent Paper 1.21.11 staff and moderation plugin targeting Java 21. Role data, punishment data, reports, and audit logs are stored separately from BreezyCore.

## Roles

OWNER, CO_OWNER, ADMIN, MODERATOR, HELPER, MEMBER. Configure verified owner/co-owner UUIDs in `config.yml`; ordinary players default to MEMBER. The server console can bootstrap roles with `/staffrole <player> <role>`. Permissions are granted from the role permission lists in this plugin's own config.

## Current commands

- `/staffrole <player> <role>`
- `/staffchat <message>`
- `/vanish`
- `/ban`, `/unban`, `/kick`, `/warn`, `/mute`, `/unmute`
- `/freeze`, `/invsee`, `/stafftp`
- `/report`, `/reports`, `/reportclose`

Regular players have plugin and server-version command aliases hidden/blocked. Staff actions are written to the audit log.

## Build

From the repository root:

```sh
gradle -p breezy-smp-netlify-sandbox-build/breezy-staff-plugin build
```

This is a development foundation. Website staff applications, appeal integration, and additional runtime testing remain unfinished.
