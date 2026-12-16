# MOVRA for Android

Download Telegram media on Android — photos, videos, voice messages, and
documents from any chat, including chats where saving is restricted.

Native Kotlin app built on TDLib. Sign in with your own Telegram account,
browse chats, tap the download button on any media message, and the file is
saved to Gallery/Downloads.

## Requirements

- Android 10+ (API 29) device
- Your own Telegram `api_id` / `api_hash` from <https://my.telegram.org>
- To build: JDK 17 + Android SDK 35

## Build & install

```sh
git clone https://github.com/elliotalien/movra.git
cd movra
cp local.properties.example local.properties
# edit local.properties: sdk.dir, api.id, api.hash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

`local.properties` is gitignored — never commit your credentials.

See [`BUILD.md`](BUILD.md) for signing and release builds, and
[`QA.md`](QA.md) for test status.

## License

GPL-3.0 — see [`LICENSE`](LICENSE). TDLib is used under the Boost Software
License 1.0. Unofficial; not affiliated with Telegram. Only save media you
have the right to save.
