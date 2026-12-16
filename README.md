# MOVRA for Android

Save any Telegram media on Android — photos, videos, voice messages, and
documents from any chat you can see, including channels and groups where
Telegram has disabled saving and forwarding.

MOVRA for Android is a native Telegram media downloader built on **TDLib** (Telegram's
official client library). Sign in with your own Telegram account, browse your
chats, tap the green **↓** button on any media message, and the file is saved
to your Gallery or Downloads folder — with progress, cancel, and resume if the
app is interrupted.

> **Status:** alpha. The app builds and its core logic is unit-tested, but
> on-device QA (sign-in, downloads, resume) is still pending. See
> [`android/QA.md`](android/QA.md).

## Features

- **Own-account sign-in** — phone number → login code → two-step password,
  plus email-confirmation and new-account registration flows. Sessions persist
  across restarts in an encrypted local database; log out any time.
- **Chat list** — your main chats, ordered by latest message, updating live.
- **Media browsing** — photos, videos, animations, round video notes, voice
  messages, audio, and documents with fast limited-byte thumbnails; albums
  grouped into one bubble with per-item downloads.
- **Downloads that survive interruptions** — up to 2 concurrent transfers with
  progress and cancel. If the app process dies mid-download, reopening MOVRA
  resumes the transfer from TDLib's cached partial file instead of starting
  over, and never saves the same file twice.
- **Saves where you expect them** — photos/videos to `DCIM/MOVRA` (Gallery),
  audio/documents to `Download/MOVRA`, streamed through MediaStore with no
  storage permissions required (Android 10+).
- **Downloads screen + notifications** — history of finished downloads you can
  open or share, with a completion notification for every save.
- **No ads, analytics, or backend** — the app talks only to Telegram servers,
  through TDLib. Nothing else.

## Requirements

- **To run it:** an Android 10+ (API 29) device and your own Telegram
  `api_id` / `api_hash` (free, from <https://my.telegram.org> → Apps).
- **To build it:** JDK 17 and the Android SDK
  (`platforms;android-35`, `build-tools;35.0.0`, `platform-tools`).
  No NDK or C++ build is needed — TDLib 1.8.72 ships as the pinned Maven
  Central artifact `io.github.tdlib-android:core:0.1.6` (all four ABIs).

## Quick start (build from source)

```sh
git clone https://github.com/elliotalien/movra.git
cd movra/android
cp local.properties.example local.properties
# edit local.properties: sdk.dir=<your Android SDK>, api.id=<your id>, api.hash=<your hash>
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` is gitignored — your credentials are compiled into your
local build only and must never be committed. Without them the app builds
fine but stops at launch with an explanatory message.

Release builds use your own signing key via the same file
(`signing.storeFile`, `signing.storePassword`, `signing.keyAlias`,
`signing.keyPassword`); without them, `assembleRelease` produces an unsigned
APK limited to ARM ABIs. Full details in [`android/README.md`](android/README.md).

## How it works

```
┌────────────────────────────── UI (Jetpack Compose) ──────────────────────────────┐
│ AuthScreen · ChatListScreen · ChatScreen · DownloadsScreen · MediaMessage        │
└──────────────────────────────▲───────────────────────────▲───────────────────────┘
                               │ StateFlow                  │ download states
┌──────────────────────────────┴───────────────────────────┴───────────────────────┐
│ Domain: AuthViewModel · ChatListViewModel · ChatViewModel · DownloadManager      │
│         ThumbnailLoader · MediaStoreSaver (pending-insert → stream → publish)    │
└──────────────────────────────▲───────────────────────────────────────────────────┘
                               │ suspend send() + update SharedFlow
┌──────────────────────────────┴───────────────────────────────────────────────────┐
│ td/: TdClient (single TDLib client, fan-out with overflow coil) · TdConfig        │
│      (credentials from BuildConfig, DB key wrapped by Android Keystore)           │
└──────────────────────────────▲───────────────────────────────────────────────────┘
                               │ JNI
                          TDLib 1.8.72  →  Telegram servers (MTProto)
```

- **Auth** is a state machine mirroring TDLib's authorization states. The same
  TDLib client is reused across logout (parameters are re-sent when TDLib
  returns to `WaitTdlibParameters`) instead of closing and recreating it.
- **Downloads** go through TDLib `downloadFile`; progress arrives as file
  updates. A cancelled copy is removed from MediaStore, and a download that
  was already saved in a previous run is detected from history instead of
  being saved twice.
- **Expired file references** (common in long-lived cached messages) surface
  as an inline error; tapping retry refreshes the message and resumes with
  the fresh file id — including for individual album items.

## Project structure

```
android/
├── app/src/main/java/com/movra/android/
│   ├── MainActivity.kt        single activity, manual routing, client ownership
│   ├── td/                    TdClient wrapper + TdConfig (Keystore-wrapped DB key)
│   ├── domain/                Auth, chat list/history, media mapping, downloads
│   ├── data/                  Download history + pending-jobs DataStore persistence
│   └── ui/                    Compose screens and components (incl. the green button)
├── app/src/test/              JVM unit tests (mappers, queue, saver, auth, codecs)
├── gradle/tdlib.version       pinned TDLib artifact record
├── QA.md                      test-target provisioning + manual QA log
└── README.md                  detailed build instructions
```

## Limitations (v1)

- **Downloader first, not a messenger** — no sending, editing, or full
  message rendering beyond what you need to find media.
- **Single account** per install; **no stories** download yet; stickers are
  placeholders.
- **Downloads continue while the app process lives.** If Android kills the
  process, transfers pause and resume automatically the next time you open
  MOVRA (no foreground service in v1).
- **Distribution is sideload/source-first.** There is no Play Store listing;
  a client that downloads restricted-saving media may not be accepted there.

## Privacy & security

- No analytics, telemetry, accounts, or servers. Network traffic goes only to
  Telegram, through TDLib.
- Your phone number, codes, and password are handed straight to TDLib's local
  auth machine and are never logged or sent anywhere else.
- The TDLib database is encrypted with a key wrapped by an Android Keystore
  key; backups are disabled (`allowBackup=false`) because Keystore keys cannot
  be restored on a new device.
- Your `api_id`/`api_hash` live only in your gitignored `local.properties`
  (and in APKs you build yourself — treat such APKs as private).

## Use & legal

Use MOVRA only for media you have the right to save. Telegram's terms and
local law apply. MOVRA is unofficial and is not affiliated with Telegram.

## License

GPL-3.0 — see [`LICENSE`](LICENSE). TDLib itself is used under the Boost
Software License 1.0 via the Maven Central artifact noted above.
