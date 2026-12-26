# MOVRA for Android

A native Kotlin + Jetpack Compose Telegram media client built on TDLib. Browse
channels, groups, and direct messages in a true-black OLED interface, inspect
media counts at a glance, preview/stream videos, and save individual files or
full filtered ZIP archives directly to Gallery and Downloads.

Current release: **`v1.0.0`**

## Features

- **Media Counts & Filters:** Server-side TDLib counts for total media and per-type tabs (`Photos`, `Videos`, `Audio`, `Files`) in every channel, group, and DM.
- **One-Click ZIP Export:** Export all media matching the active filter into a single `.zip` archive in `Download/MOVRA` with live file/byte progress, `%`, instant `Stop`, and background continuation while switching chats.
- **Smart Auto-Download:** Direct messages (DMs) auto-download new incoming media by default; channels and groups are managed centrally from **Settings → Auto-download** with per-type filters (`Photos & GIFs`, `Videos`, `Audio & voice`, `Files`).
- **Downloads Manager:** Live progress cards showing `%`, byte progress, `Started HH:mm`, per-item `Stop`, completed history with `Finished` timestamps, and tap-to-open support (including `.zip`).
- **Inline Media & Video Player:** Replace-in-place download buttons on file/audio/voice rows, full-screen image viewer, and a streaming video player that starts **muted by default** with a mute/unmute toggle.
- **OLED Dark UI:** True-black (`#000000`) X Lights Out design, divider-free chat list and settings, anchored scroll positions when loading older messages, and optional **Hide text messages** mode.
- **Sign-In:** Searchable country code picker with flags and automatic detection via SIM card (`simCountryIso`), network (`networkCountryIso`), and device locale.
- **In-App Updates:** Checks GitHub Releases over HTTPS, verifies redirect schemes and sanitized filenames, and downloads APKs with progress in **Settings**.
- **Security & Privacy:** TDLib database encryption key is generated via `SecureRandom` and protected with AndroidKeyStore AES-GCM. `android:allowBackup="false"`, private `FileProvider` scope (`cache/updates/`), HTTPS-only update downloads, and sanitized ZIP entry names.

## Requirements

- Android 10+ (API 29) device
- Your own Telegram `api_id` / `api_hash` from <https://my.telegram.org>
- To build: JDK 17 + Android SDK 35

## Build & Install

```sh
git clone https://github.com/elliotalien/movra.git
cd movra
cp local.properties.example local.properties
# edit local.properties: sdk.dir, api.id, api.hash
./gradlew :app:testDebugUnitTest :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` is gitignored — never commit your Telegram API credentials.
For CI/release builds, supply `MOVRA_API_ID` and `MOVRA_API_HASH` as repository
secrets. See [`BUILD.md`](BUILD.md) for signing/release details,
[`DESIGN.md`](DESIGN.md) for UI guidelines, and [`QA.md`](QA.md) for test status.

## License

GPL-3.0 — see [`LICENSE`](LICENSE). TDLib is used under the Boost Software
License 1.0. Unofficial client; not affiliated with Telegram. Only save media
you have the right to save.
