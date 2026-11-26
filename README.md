# OBD Main

An Android app for OBD-II car diagnostics: quick and full scans, freeze frames, live data, drive tests and an offline trouble code lookup. No ads, no payments.

## Modules

| Module | Contents |
| --- | --- |
| `core` | Plain Kotlin: OBD protocol and diagnostics, unit tested without Android |
| `transport` | Adapter links: Bluetooth, Bluetooth LE, Wi-Fi and USB |
| `app` | Compose UI, navigation and connection state |
| `tools/sim` | A simulated vehicle with an ELM327 adapter on the network, see `tools/sim/README.md` |

## Build

```bash
./gradlew :core:test :app:lintDebug :app:assembleDebug
python3 tools/sim/check.py
```

Release builds are signed when `keystore.properties` (with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`) exists in the project root. It and the keystore stay out of git.

Screenshots of the main screens, drawn on the JVM with sample data and no emulator, are refreshed into `app/build/outputs/roborazzi/`; copy them to `screenshots/` when the UI changes:

```bash
./gradlew :app:testDebugUnitTest -Pobdmain.server= -Pobdmain.patreon=https://www.patreon.com/example --tests 'app.obdmain.Screenshots'
```

## Trying it without a car

```bash
python3 tools/sim city --fault P0301 --wait 600
```

Then press Connect in the app on the emulator. On Android 17 the app needs the local network permission to reach a Wi-Fi adapter.

## Server

The app talks to `server/` (see `SERVER_PLAN.md`): anonymous reports go to `POST /v1/reports` only when the user turns on "Share anonymous data", and `GET /v1/knowledge` brings back what usually fixes each code. The address comes from the Gradle property `obdmain.server`; debug builds default to `http://10.0.2.2:8080`, the host as seen from the emulator, and release builds send nothing unless it is set:

```bash
./gradlew :app:assembleRelease -Pobdmain.server=https://api.example.com
```

The About screen shows a Patreon link and a privacy policy link only when `obdmain.patreon` and `obdmain.privacy` are set.

## Translations

English is the base language. Every user-facing text lives in `app/src/main/res/values/strings.xml`; lint fails the build on hardcoded text. Add a language with `values-<code>/strings.xml`.

## License

MIT, see `LICENSE`. Bundled data keeps its own license, see `NOTICE.md`.
