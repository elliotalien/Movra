# MOVRA for Android

## What it is

A native Android app that saves Telegram media — photos, videos, voice messages, audio, and documents — from any chat, including chats where saving is restricted. It is built on TDLib, uses the user's own Telegram account, and writes finished files to Gallery/Downloads.

## Audience and job

People who already use Telegram on a phone and want to keep a copy of media they can see. The job is narrow: sign in once, find a chat, tap one button on the media they want, and know where the file went.

## Core flow

1. Sign in with a phone number, login code, and two-step password if enabled.
2. Browse the main chat list.
3. Open a chat and view its media messages.
4. Tap the download button on a photo, video, voice note, audio file, document, or album item.
5. Follow progress or retry a failed transfer.
6. Open a saved file from the in-app Downloads list or from Gallery/Downloads.

## Product constraints

- Native Android, Kotlin and Jetpack Compose, Android 10+ (API 29).
- Material 3 structure, motion, and 48dp minimum touch targets.
- Always-dark true-black OLED interface (`#000000` canvas, `#16181C` surfaces, `#2F3336` hairlines).
- X Blue (`#1D9BF0`) stays the single interactive accent.
- Existing sign-in, download, retry, cancel, album, history, ZIP export, and Back behavior stays intact.
- The app is unofficial and not affiliated with Telegram.

## Brand and interface character

A quiet instrument for saving media. It refuses the busy messenger-clone look and the gradient-glass AI look. The interface is mostly pure black, flat elevated surfaces, and hairlines; the loud moments are the X Blue progress arc and the green completion check.

Source files for the visual system: `app/src/main/java/com/movra/android/ui/theme/Theme.kt`, `ui/components/`, and the screens in `ui/`.
