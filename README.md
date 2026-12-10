# ObdNex

[![CI](https://github.com/acpdk/obdnex/actions/workflows/ci.yml/badge.svg)](https://github.com/acpdk/obdnex/actions/workflows/ci.yml)
[![Security](https://github.com/acpdk/obdnex/actions/workflows/security.yml/badge.svg)](https://github.com/acpdk/obdnex/actions/workflows/security.yml)
[![License: MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

An Android app for OBD-II car diagnostics: quick and full scans, freeze frames, live data, drive tests and an offline trouble code lookup. No ads, no payments.

> **Most of ObdNex was written by large language models**, its code, tests and documentation, and reviewed by one person. It reads and can clear trouble codes in a real car: check what it tells you before you act on it.

**Status:** in development, not yet on Google Play. What comes next is in [docs/roadmap.md](docs/roadmap.md) and the known limits in [docs/debt.md](docs/debt.md). To help, read [CONTRIBUTING.md](CONTRIBUTING.md); to report a vulnerability, [SECURITY.md](SECURITY.md).

<p align="center">
  <img src="screenshots/01-home.png" width="200" alt="Home screen">
  <img src="screenshots/03-quick-scan-faults.png" width="200" alt="Quick scan with trouble codes">
  <img src="screenshots/06-live-cards.png" width="200" alt="Live data cards">
  <img src="screenshots/08-live-charts.png" width="200" alt="Live data charts">
</p>

More in [screenshots/](screenshots).

## Features

- **Scans:** a quick scan of the engine and a full scan of every module that answers, with freeze frames and readiness monitors.
- **Clearing codes:** over OBD-II, and over UDS for modules on CAN cars, with a clear report when the car turns it down.
- **Live data:** cards and charts, templates, recordings to study later and each car's usual values.
- **Drive tests:** guided checks of fuel trims, oxygen sensors, thermostat, air flow, charging and misfires.
- **Offline lookup:** more than 9,500 trouble codes with causes, symptoms and repair hints, plus VIN decoding.
- **Adapters:** ELM327-compatible over Bluetooth, Bluetooth LE, Wi-Fi and USB.
- **Private by default:** no accounts, no ads and no location permission. Anonymous reports are opt-in and off by default.
- **Translated** into 16 languages besides English.

## Requirements

- Android 8.0 (API 26) or later.
- An ELM327-compatible OBD-II adapter, or the simulator below.
- To build: JDK 17 and the Android SDK.

## Modules

| Module | Contents |
| --- | --- |
| `core` | Plain Kotlin: OBD protocol and diagnostics, unit tested without Android |
| `transport` | Adapter links: Bluetooth, Bluetooth LE, Wi-Fi and USB |
| `data` | Room database: profiles, history and the report outbox |
| `app` | Compose UI, navigation and connection state |
| `baselineprofile` | Generates the app's Baseline Profile on an emulator |
| `tools/sim` | A simulated vehicle with an ELM327 adapter on the network, see `tools/sim/README.md` |

## Build

```bash
make app        # tests, coverage, lint, debug APK and the simulator check, as in CI
make ci         # the above plus gitleaks and zizmor, if installed
```

Release builds are signed when `keystore.properties` (with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`) exists in the project root. It and the keystore stay out of git.

Screenshots of the main screens, drawn on the JVM with sample data and no emulator, are refreshed into `app/build/outputs/roborazzi/`; copy them to `screenshots/` when the UI changes:

```bash
./gradlew :app:testDebugUnitTest -Pobdnex.server= --tests 'com.acpdk.obdnex.Screenshots'
```

The Baseline Profile tells Android which code to compile ahead of time, so the app starts faster from the first launch. Regenerate it after large UI changes, on a computer with an emulator (KVM on Linux), and commit the file it writes to `app/src/release/generated/baselineProfiles/`:

```bash
./gradlew :app:generateBaselineProfile
```

## Trying it without a car

```bash
python3 tools/sim city --fault P0301 --wait 600
```

Then press Connect in the app on the emulator. On Android 17 the app needs the local network permission to reach a Wi-Fi adapter.

Add `--refuse-clear` to see how the app reports a car that turns down clearing the codes.

## Server

The app talks to the server in [acpdk/obdnex-server](https://github.com/acpdk/obdnex-server): anonymous reports go to `POST /v1/reports` only when the user turns on "Share anonymous data", and `GET /v1/knowledge` brings back what usually fixes each code. The address comes from the Gradle property `obdnex.server`; debug builds default to `http://10.0.2.2:8080`, the host as seen from the emulator, and release builds send nothing unless it is set:

```bash
./gradlew :app:assembleRelease -Pobdnex.server=https://api.example.com
```

The About screen links to [acpdk.com](https://acpdk.com), the Supporters page and, when `obdnex.privacy` is set, the privacy policy. The Supporters page shows the GitHub Sponsors text and button only when `obdnex.sponsors` is set to a GitHub Sponsors page, such as `https://github.com/sponsors/acpdk` (without it, the page still lists names but does not invite anyone to join); its names come from `app/src/main/assets/supporters.json`, `{"supporters": [{"name": "Ana", "tier": 1}]}`, with tier 1 to 3, and are updated with each release.

## Translations

English is the base language, translated into Spanish, Portuguese (Brazil), French, German, Italian, Dutch, Polish, Turkish, Russian, Ukrainian, Arabic, Hindi, Indonesian, Japanese, Korean and Chinese (Simplified). Every user-facing text lives in `app/src/main/res/values/strings.xml`; lint fails the build on hardcoded text or a missing translation. Add a language with `values-<code>/strings.xml`. Sensor names and trouble code descriptions come from the bundled data and stay in English.

## Releases

Versions follow [SemVer](https://semver.org/) and are listed in `CHANGELOG.md`. Pushing a tag `vX.Y.Z` that matches `versionName` builds the signed release APK and publishes it on GitHub Releases with `SHA256SUMS` and the signing certificate. To check a download:

```bash
sha256sum -c SHA256SUMS
apksigner verify --print-certs obdnex-vX.Y.Z.apk   # compare with signing-certificate.txt
```

## License

MIT, see `LICENSE`. Bundled data keeps its own license, see `NOTICE.md`.
