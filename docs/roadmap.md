# Roadmap

ObdNex is an Android app for OBD-II diagnostics that works without accounts, ads or payments. This page lists what is next; the known limits are in [debt.md](debt.md).

## Design principles

- **Diagnostics only.** Reading and clearing trouble codes, live data and guided tests. No maps, routes or driving scores.
- **Private by default.** No location permission, no accounts and no Android backup. Profiles, history and recordings stay on the phone.
- **No server.** The app sends nothing on its own; data leaves the phone only when the user shares a report or a backup.
- **Every text is translatable.** Lint, run in the CI, fails on hardcoded text or a missing translation.
- **Testable without a car.** Protocol and diagnostics live in plain Kotlin (`core`), and `tools/sim` simulates a car and an ELM327 adapter.

## Next

- Versioned releases: signed APKs with checksums on each `vX.Y.Z` tag.
- Line coverage threshold for `core` and one local command that reproduces the CI.
- Unit tests for the `transport` and `data` modules.
- A Google Play release, with the closed test Play requires for new personal developer accounts.

## Later

- Passive CAN bus reading.
- More manufacturer-specific data for modules other than the engine.
- Community translations through a hosted translation platform.
