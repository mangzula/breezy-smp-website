# Breezy SMP server plugins

This workspace contains the server-side Java plugins. It is separate from the Cloudflare website runtime even though it currently lives in the same Git repository.

## Target
- Paper 1.21.11
- Build JDK: Java 25
- Bytecode release: Java 21 for Paper compatibility
- Gradle multi-project build

## Modules
- **BreezyCore** — native Money economy and core gameplay systems. It must not depend on EssentialsX or Vault for economy.
- **BreezyStaff** — independent role and permission database. Role data is not stored in BreezyCore.

## Current foundation
- BreezyCore: persistent YAML accounts, $0 default balance, balance, pay, and baltop commands.
- Player payments have no configured tax or transfer cap and require the sender to have earned Money first.
- BreezyStaff: persistent YAML role assignments, Member default, configurable Owner UUID, Co-Owner role, and staffrole command.
- Website store delivery is planned inside BreezyCore and must remain in PayPal Sandbox until end-to-end delivery and duplicate protection are tested.
- The shop command is intentionally deferred until all other systems are complete.

## Important production work still required
This is an initial source foundation, not a release. Before production use, add and test the remaining economy/gameplay commands, audit all permissions and role hierarchy, integrate BreezyLink and BreezyStats, implement store delivery with idempotency, and test persistence/restart behavior on the actual Paper server. Do not install this build on the live server yet.
