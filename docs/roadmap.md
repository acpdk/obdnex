# Roadmap

ObdNex is an Android app for OBD-II diagnostics that works without accounts, ads or payments. This page lists what is next; the known limits are in [debt.md](debt.md).

## Design principles

- **Diagnostics only.** Reading and clearing trouble codes, live data and guided tests. No maps, routes or driving scores.
- **Private by default.** No location permission, no accounts and no Android backup. Profiles, history and recordings stay on the phone.
- **Anonymous reports are opt-in** and off by default. A report never carries the full VIN (at most its first 8 characters, which name the vehicle type), the profile name, GPS or a device identifier, and each one has a new random id, so two reports cannot be linked. The Shared data screen shows what was sent.
- **Every text is translatable.** Lint fails the build on hardcoded text or a missing translation.
- **Testable without a car.** Protocol and diagnostics live in plain Kotlin (`core`), and `tools/sim` simulates a car and an ELM327 adapter.

## Next

- Versioned releases: signed APKs with checksums on each `vX.Y.Z` tag.
- Line coverage threshold for `core` and one local command that reproduces the CI.
- Property tests with random and malformed adapter answers for the OBD and ELM327 parsers.
- Unit tests for the `transport` and `data` modules.
- A Google Play release, with the closed test Play requires for new developer accounts.

## Later

- Passive CAN bus reading.
- More manufacturer-specific data for modules other than the engine.
- Community translations through a hosted translation platform.
