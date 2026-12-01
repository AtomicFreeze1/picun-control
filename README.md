# Picun Control

An unofficial, offline, native Android app for Picun earbuds and headphones. It replaces the
official **Picun Audio** uni-app with a small Kotlin/Jetpack Compose app that talks to the earbuds
directly over Bluetooth LE.

No account. No internet permission. No location permission on Android 12+. No analytics, ads or
crash reporting. The model catalogue is bundled in the APK.

> Picun Control is not affiliated with Picun. “Picun” is used only to describe compatibility.

<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1.png" width="280" alt="Device screen" />
<img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2.png" width="280" alt="Equalizer" />

## Features

- **Low latency / game mode** — the first feature confirmed on real hardware (ANC-05Max).
- **Noise control** — off, ANC and transparency, with family-A strength levels and adaptive ANC.
- **10-band equalizer** — 31 Hz…16 kHz, −6…+6 dB, built-in and locally saved presets, overall
  level and bass sliders (bass linked to the overall level or independent).
- **Battery** — one ring for over-ear headphones, left/right for earbuds; refreshed every minute.
  Sources: the earbuds' own reply, the standard Bluetooth Battery Service (if offered) and the level
  Android receives over the audio link, shown as a cross-check.
- **Ambient boost** — Live-Listen style: the phone/tablet microphone, filtered (rumble cut, optional
  voice emphasis), amplified 0…20 dB and limited, played live to the Bluetooth headphones. Runs as a
  foreground service with a notification and stops when the headphones disconnect.
- **Volume**, play/pause/next/previous, spatial audio, prompt language.
- **Find my earbuds**, mic mode, volume limit, leak-proof sound mode.
- **Model-specific extras** — RGB light, heating, head tracking, touch controls, wear detection,
  wind-noise reduction, LDAC, bass boost, sleep mode.
- **Model database** — the public Picun catalogue (112 products) decides which cards to show.
  Unknown models stay read-only until the user opts into experimental controls.
- **Updates** (GitHub build) — manual and automatic update check, download and install, like a
  phone maker's software-update screen.
- **Diagnostics** — CRC-checked raw hex log, protocol detection, and read-only probes for every
  command, so users can map new models and report results.
- **Safety** — every incoming packet is length- and CRC-validated; destructive commands (rename,
  clear pairing, factory reset) are behind explicit confirmation dialogs.

## Languages

English, German, Danish, French, Russian and Arabic (right-to-left). The app follows the system
language; on Android 13+ it can also be set per app in the system settings. All user-visible text,
including connection errors and the diagnostics log notes, lives in `res/values*/strings.xml`.

## Design

A frosted-glass ("liquid glass") interface written in plain Compose, without extra UI libraries:
translucent cards with a bevelled rim over a slowly drifting colour backdrop, top bars that blur
the content scrolling underneath (real backdrop blur on Android 12+, tinted fallback below),
control-centre style quick tiles, battery rings, an EQ response curve, and system-style
switches, segmented controls and sliders. Light and dark themes follow the system; the backdrop
stays still when system animations are switched off. The kit lives in `ui/Glass.kt`, colours and
type in `ui/theme/`.

## Supported hardware

The protocol covers two framing families:

| Family | Products | Status |
|---|---|---|
| A (`FC FA`) | `device_model 0001` — ANC-05Max, F6, F8, NC60, W3, H-series, most of the catalogue | Game mode verified on ANC-05Max; other controls implemented from the protocol and awaiting hardware confirmation |
| B (`AN03`) | `device_model 01` — F2 | Implemented from the reverse-engineered protocol; **no hardware test yet** |

The ANC-05Max is delisted from Picun's catalogue, which is why newer official app versions no
longer show it. The BLE service is still there.

## Install

- **APK (GitHub releases):** the GitHub build has a built-in updater — Settings → Updates
  (“Check for updates”, “Check for updates automatically”). It asks GitHub about twice a day,
  shows a notification and a “Software update” dialog, downloads the APK attached to the release
  and hands it to Android's installer.
- **APK, self-built:** see the instructions below.
- **F-Droid:** store texts and screenshots are under `fastlane/`, the build recipe for the
  `fdroiddata` merge request is `fdroid/io.github.picuncontrol.yml`; publication is pending.

## Build

Requirements: JDK 17+, Android SDK with API 37.

There are two distributions (product flavors) from the same source:

| Flavor | Updater | Network permission | Used for |
|---|---|---|---|
| `github` | yes (GitHub releases of this repository only) | `INTERNET`, `REQUEST_INSTALL_PACKAGES` | APKs attached to GitHub releases |
| `fdroid` | no | none | F-Droid (updates come from F-Droid) |

```bash
./gradlew testGithubDebugUnitTest testFdroidDebugUnitTest assembleGithubDebug
# debug APK: app/build/outputs/apk/github/debug/app-github-debug.apk
```

No `local.properties` is committed; point `sdk.dir` at your Android SDK.

### Release signing

F-Droid builds the app from source and signs it with its own key, so the repository contains
no signing setup that F-Droid needs. For your own releases (for example APKs attached to GitHub
releases, or reproducible builds that F-Droid ships with your signature) use one fixed key:

1. Create the key once, on your own computer (keep the file and passwords private and backed up;
   if the key is lost, installed copies can no longer be updated):

   ```bash
   keytool -genkeypair -v -keystore picun-control-release.jks -storetype PKCS12 \
     -alias picun-control -keyalg RSA -keysize 4096 -validity 10950
   ```

2. Put the file in the project root and create `keystore.properties` next to it:

   ```properties
   storeFile=picun-control-release.jks
   storePassword=<your store password>
   keyAlias=picun-control
   keyPassword=<your key password>
   ```

   Both files are listed in `.gitignore` and must never be committed.

3. Build: `./gradlew assembleGithubRelease` →
   `app/build/outputs/apk/github/release/app-github-release.apk`.

#### Publishing an update (built-in updater)

The workflow `.github/workflows/release.yml` builds, signs and attaches the APK whenever a GitHub
release is published. The key never goes into the repository; the workflow reads it from four
repository secrets (GitHub → Settings → Secrets and variables → Actions):
`SIGNING_KEYSTORE_BASE64` (the `.jks` file, base64-encoded: `base64 -w0 file.jks`),
`SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and `SIGNING_KEY_PASSWORD`. Then:

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts` (and add a changelog).
2. Publish a GitHub release whose tag is `v` + `versionName` (for example `v1.4`).
3. The workflow attaches `PicunControl-<version>.apk`; installed apps find it on their next check.

The updater only downloads `https://github.com/<repo>/releases/download/…`, and installs nothing
unless the APK has this package name, a higher version code and the same signing key.

Without `keystore.properties` the release build stays unsigned (as F-Droid expects). The key's
SHA-256 fingerprint for F-Droid's `AllowedAPKSigningKeys` is shown by
`keytool -list -v -keystore picun-control-release.jks` (lower case, without colons).

Switching an installed copy between differently signed builds (test APK, your key, F-Droid)
requires uninstalling once; Android refuses updates signed with a different key.

## How it works

```
app/src/main/kotlin/io/github/picuncontrol/
  protocol/   Protocol.kt   frame builders, CRC-8/MAXIM and CRC-16/ARC, validated parser
              Commands.kt   typed command table (both families)
              Replies.kt    tolerant reply decoders
              Advertisement.kt  manufacturer-data → family / product IDs
  ble/        PicunConnection.kt  scan, GATT connect, notify, op queue, reconnect
  model/      bundled catalogue, feature gating, family filtering
  data/       local preferences and custom EQ presets
  ui/         Compose screens, cards, the glass UI kit (Glass.kt) and the session ViewModel
```

Design rules:

- `Protocol`/`Commands`/`Replies` are pure Kotlin and unit-tested against known byte vectors.
- UI state comes from earbud replies, not optimistic taps (EQ editing is a local draft).
- Writes are serialized with a gap and retried; incoming packets with a bad CRC are dropped.
- The app has **no network permission**. The catalogue and all presets live on the phone.

The protocol was reverse-engineered from the official app's JavaScript bundle. The detailed
reverse-engineering notes are kept outside the published repository.

### Protocol verification status

**Picun F8 Max (0001/0064), user report 2026-11-30:** connection, Family A detection and the battery
reply work; the reply carries the single headphone battery in the "left" slot (shown as 30 %).
The percentage matches the level Android receives from the headset (both 30 %).
Head tracking (0x7D) reports on once spatial audio is enabled, and recentering (0x7E 01) is
acknowledged by the device with a 0x7E reply. ANC levels 1–16 (`0x76 01 00 LL`) are stored and
reported back, and the level is audible (more hiss at 16 than at 1). Transparency stores level 0
whatever level is sent, and low/high sound the same: the F8 Max has one fixed transparency level,
so the app hides the selector once the device answers like that. Its catalogue entry sets `defer_switch`
(latency switch), so the app now offers game mode (0x78) there too; the F8 Max accepts it and reports it as on
(user report 2026-12-01; whether the audio delay actually shrinks is not yet confirmed). In one
session every write (EQ and even the battery query) was rejected by Android's Bluetooth stack
while the link still showed as connected; the app now treats two commands given up in a row as a
dead link and reconnects. Whether EQ writes (0x77) are audible on the F8 Max is still UNVERIFIED. The find sound (0x6F) plays audibly on the
F8 Max (confirmed by ear).

Only two things are confirmed by ear on real ANC-05Max hardware: the BLE service/characteristics
and the game-mode toggle (`FC FA 01 78 01 D8` / `FC FA 01 78 00 86`). Everything else is
implemented from the official app's JavaScript and is still unverified. The Diagnostics screen
exists to change that: connect a model, tap the probes, and record the raw replies.

## Privacy

- F-Droid build: no `INTERNET` permission in the merged manifest.
- GitHub build: `INTERNET` is used for one thing only, the updater — a request to
  `api.github.com/repos/<repo>/releases/latest` and, when you install an update, the APK download
  from this repository's releases. No identifiers are sent (generic `User-Agent`), and automatic
  checks can be switched off in Settings → Updates.
- No account, login, cloud sync or other server calls at runtime.
- No location permission on Android 12+ (`BLUETOOTH_SCAN` is declared with `neverForLocation`).
- Android 11 and older still require location permission for any BLE scan; the app never reads or
  stores location.
- Local presets are stored in app-private `SharedPreferences`; Android backup is disabled.
- Microphone (`RECORD_AUDIO`) is requested only when ambient boost is switched on. Audio goes straight
  from the microphone to the headphones; nothing is recorded, stored or sent.
- Optional “find my earbuds” is a beep on the earbuds, not a location log.

## Development

```bash
./gradlew testGithubDebugUnitTest testFdroidDebugUnitTest   # protocol vectors, parsers, catalogue
./gradlew assembleGithubDebug
```

A debug-only UI preview is available without hardware:

```bash
adb shell am start -n io.github.picuncontrol/.MainActivity --ez demo true
```

It fills the screens with sample values and sends no BLE traffic. Release builds ignore the extra.

## License

GPL-3.0-only. See [`LICENSE`](LICENSE).
