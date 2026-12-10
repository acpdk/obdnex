# Changelog

All notable changes to this project are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/). Releases are tagged `vX.Y.Z`, matching `versionName` in `app/build.gradle.kts`.

## [Unreleased]

### Added

- Diagnosis over ELM327 adapters by Bluetooth, Bluetooth LE, Wi-Fi and USB: fault codes, freeze frames, live data, recordings and guided tests.
- Offline fault database with causes, symptoms and repair estimates.
- Optional anonymous reports to the ObdNex server, off by default.
- Simulated vehicle in `tools/sim` for testing without a car.

### Changed

- Live data reads distances, times and energy every 30 cycles instead of every 10, and oxygen, NOx, particulate and gear sensors every cycle instead of every 10. Slower PIDs take turns instead of all landing on the same cycle.
