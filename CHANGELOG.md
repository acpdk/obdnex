# Changelog

All notable changes to this project are documented here. The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and versions follow [Semantic Versioning](https://semver.org/). Releases are tagged `vX.Y.Z`, matching `versionName` in `app/build.gradle.kts`.

## [Unreleased]

### Added

- Diagnosis over ELM327 adapters by Bluetooth, Bluetooth LE, Wi-Fi and USB: fault codes, freeze frames, live data, recordings and guided tests.
- Offline fault database with causes, symptoms and repair estimates.
- Optional anonymous reports to the ObdNex server, off by default.
- Simulated vehicle in `tools/sim` for testing without a car.

### Changed

- The fault catalog is split at build time into a title index and small files by code prefix, so a search no longer parses the whole 17 MB catalog and opening a code reads about 0.5 MB instead of scanning all of it.
