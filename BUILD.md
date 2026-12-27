# MOVRA for Android

Native Android app for downloading Telegram media: sign in with your own
Telegram account (via TDLib), browse chats, and download any media — including
media in chats where saving/forwarding is restricted — to Gallery/Downloads.

## Prerequisites

- JDK 17 (the build does not need a system-wide install;
  `JAVA_HOME` just has to point at one)
- Android SDK with `platforms;android-35`, `build-tools;35.0.0`, `platform-tools`
- No NDK and no C++ build: TDLib (1.8.72) ships as the pinned Maven Central
  artifact `io.github.tdlib-android:core:0.1.6` (see `gradle/tdlib.version`)

## Credentials (required to run, never committed)

1. Create an app at <https://my.telegram.org> → Apps to get `api_id`/`api_hash`.
2. Copy `local.properties.example` to `local.properties` and fill in:
   - `sdk.dir=` — your Android SDK path
   - `api.id=`, `api.hash=` — your Telegram API credentials

`local.properties` is gitignored. Without credentials the app builds fine but
shows a "api_id/api_hash missing" fatal screen at launch (by design).

Optional release signing keys in the same file:

```properties
signing.storeFile=/path/to/release.keystore
signing.storePassword=...
signing.keyAlias=...
signing.keyPassword=...
```

Without them, `assembleRelease` falls back to the debug signing key (fine for
local installs, not for distribution).

## Build

```sh
# from the repository root:
./gradlew :app:testDebugUnitTest   # JVM unit tests
./gradlew :app:assembleDebug       # debug APK (all ABIs, for emulator + devices)
./gradlew :app:assembleRelease     # release APK (arm64-v8a)
```

Install on a connected device/emulator:

```sh
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## How it works

- **Login** — phone → code → 2FA password (plus email-confirmation and
  registration flows) driven by TDLib's authorization state machine. The
  session persists in TDLib's encrypted local database across restarts.
- **Chats/media** — TDLib `getChatHistory` with thumbnail-first rendering;
  albums are grouped into a single bubble with per-item download buttons.
- **Downloads** — max 2 concurrent `downloadFile` transfers with progress;
  on completion the file is streamed into MediaStore (`DCIM/MOVRA` for
  photos/videos, `Downloads/MOVRA` — shown as Download — for audio/documents),
  recorded in the Downloads screen, and announced with a notification.
- **Limits of v1** — read/download only (no sending), single account,
  downloads pause if the process is killed and resume when the app reopens,
  stickers/stories are placeholders.

See `QA.md` for the current test-device/fixture status.
