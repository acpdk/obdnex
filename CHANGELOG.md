# Changelog

All notable changes to this project are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/). Releases are tagged `vX.Y.Z`, matching `versionName` in `app/build.gradle.kts`.

## [Unreleased]

## [0.1.0] - 2026-12-13

First release.

### Added

- Diagnosis over ELM327 adapters by Bluetooth, Bluetooth LE, Wi-Fi and USB: fault codes, freeze frames, live data, recordings and guided tests.
- Offline fault database with causes, symptoms and repair estimates.
- Simulated vehicle in `tools/sim` for testing without a car.
- Tolerance of misbehaving adapter clones: commands echoed after `ATE0` on every link, and on Bluetooth and Wi-Fi also late duplicate answers, answers split into tiny packets or padded with NUL bytes, and adapters that go silent, all covered by tests.
- Gradle checks every dependency artifact against recorded SHA-256 checksums, and a nightly job fuzzes the scanner with new seeds.
- A form to report how the app works with a car and an adapter.
- A `baselineprofile` module that generates a Baseline Profile, the profile installer and the generated profile for launch up to the first screen, so release builds start faster from the first run.

### Changed

- Freeze frames ask only for the PIDs each frame stores, three at a time on CAN, instead of one request per supported PID.
- Live data adds each reading without copying the sensor's history, and the card sparklines no longer copy their samples on every redraw.
- The fault catalog is split at build time into a title index and small files by code prefix, so a search no longer parses the whole 17 MB catalog and opening a code reads about 0.5 MB instead of scanning all of it.
- The bundled manufacturer data is read once per car and as soon as it connects, instead of twice per live screen or full scan, so neither waits for the 20 MB file.
- Live data reads distances, times and energy every 30 cycles instead of every 10, and oxygen, NOx, particulate and gear sensors every cycle instead of every 10. Slower PIDs take turns instead of all landing on the same cycle.
