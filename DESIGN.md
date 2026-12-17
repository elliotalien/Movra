---
name: MOVRA for Android
description: A quiet instrument for saving Telegram media — ink, paper, hairlines, one signal green.
colors:
  ink: "#161A18"
  ink-text: "#171A18"
  paper: "#F3F1EB"
  paper-raised: "#F9F8F4"
  paper-muted: "#EAE7DF"
  muted-ink: "#636861"
  hairline: "#E0DDD4"
  signal-green: "#0B7A53"
  signal-ink: "#FFFFFF"
  green-tint: "#D7EFE4"
  dark-ink: "#0D1110"
  dark-surface: "#141A17"
  dark-raised: "#232B27"
  dark-text: "#EDEBE4"
  dark-muted: "#A8AFA9"
  dark-hairline: "#2A322E"
  dark-green: "#56D6A5"
  dark-green-tint: "#123C2E"
  danger: "#B3261E"
  danger-tint: "#F8E3DF"
typography:
  headline-large:
    fontFamily: "Roboto, sans-serif"
    fontSize: "32sp"
    fontWeight: 500
    lineHeight: "40sp"
    letterSpacing: "-0.5sp"
  headline-medium:
    fontFamily: "Roboto, sans-serif"
    fontSize: "28sp"
    fontWeight: 500
    lineHeight: "36sp"
    letterSpacing: "-0.4sp"
  title-large:
    fontFamily: "Roboto, sans-serif"
    fontSize: "20sp"
    fontWeight: 600
    lineHeight: "28sp"
    letterSpacing: "-0.2sp"
  title-medium:
    fontFamily: "Roboto, sans-serif"
    fontSize: "16sp"
    fontWeight: 600
    lineHeight: "24sp"
    letterSpacing: "-0.1sp"
  title-small:
    fontFamily: "Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
    letterSpacing: "0sp"
  body-large:
    fontFamily: "Roboto, sans-serif"
    fontSize: "16sp"
    fontWeight: 400
    lineHeight: "24sp"
    letterSpacing: "0.1sp"
  body-medium:
    fontFamily: "Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 400
    lineHeight: "21sp"
    letterSpacing: "0.1sp"
  body-small:
    fontFamily: "Roboto, sans-serif"
    fontSize: "13sp"
    fontWeight: 400
    lineHeight: "19sp"
    letterSpacing: "0.15sp"
  label-large:
    fontFamily: "Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
    letterSpacing: "0.2sp"
  label-medium:
    fontFamily: "Roboto, sans-serif"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: "16sp"
    letterSpacing: "0.3sp"
  label-small:
    fontFamily: "Roboto, sans-serif"
    fontSize: "11sp"
    fontWeight: 500
    lineHeight: "16sp"
    letterSpacing: "0.4sp"
rounded:
  xs: "6px"
  sm: "10px"
  md: "14px"
  lg: "18px"
  xl: "24px"
spacing:
  xs: "4px"
  sm: "8px"
  md: "12px"
  lg: "16px"
  xl: "20px"
  "2xl": "24px"
  "3xl": "32px"
  "4xl": "64px"
components:
  button-primary:
    backgroundColor: "{colors.ink}"
    textColor: "{colors.paper-raised}"
    typography: "{typography.label-large}"
    rounded: "{rounded.md}"
    height: "52px"
  button-disabled:
    backgroundColor: "{colors.paper-muted}"
    textColor: "{colors.muted-ink}"
    typography: "{typography.label-large}"
    rounded: "{rounded.md}"
    height: "52px"
  field:
    backgroundColor: "transparent"
    textColor: "{colors.ink-text}"
    typography: "{typography.body-large}"
    rounded: "{rounded.md}"
  download-button-idle:
    backgroundColor: "#0000008C"
    textColor: "{colors.signal-ink}"
    rounded: "{rounded.xl}"
    size: "48px"
  download-button-done:
    backgroundColor: "{colors.signal-ink}"
    textColor: "{colors.ink}"
    rounded: "{rounded.xl}"
    size: "48px"
  download-button-failed:
    backgroundColor: "{colors.danger-tint}"
    textColor: "{colors.danger}"
    rounded: "{rounded.xl}"
    size: "48px"
  media-tile:
    backgroundColor: "{colors.paper-muted}"
    rounded: "{rounded.md}"
  row-avatar:
    backgroundColor: "{colors.paper-muted}"
    textColor: "{colors.ink-text}"
    rounded: "{rounded.md}"
    size: "44px"
---

# Design System: MOVRA for Android

## Overview

**Creative North Star: "The Quiet Instrument"**

MOVRA is a tool for one job: saving media. The interface behaves like a well-made field instrument — warm paper in daylight, near-black green-tinted ink at night, fine rules between items, and a single signal green that marks the download act. Content is the subject. Chrome stays thin.

The opposite is also the brief: no messenger-clone density, no gradient-glass panels, no decorative shadows, no rounded cards inside rounded cards. Media sits flush on the background without chat bubbles. A chat reads like an orderly contact sheet, not a conversation toy.

**Key Characteristics:**
- Warm-neutral paper light theme and green-cast near-black dark theme.
- Ink primary buttons; paper primary buttons in dark.
- Signal green only on the green-tinted media controls: download, progress, completion, focus borders, and loading.
- Authored line icons on a 24-unit grid with a 2dp round-cap stroke.
- Tonal layering and hairline dividers, never drop shadows.
- Modest corner radii: 6, 10, 14, 18, 24.
- Roboto through the Material 3 type scale; no decorative display face.

## Colors

The palette is Restrained: two tinted neutrals carry almost every surface, and one green does all the accent work.

### Primary
- **Ink** (`#161A18` light, `#ECEAE3` dark): primary buttons, active text, key icons. In the dark theme the role flips to warm paper.

### Tertiary
- **Signal Green** (`#0B7A53` light, `#56D6A5` dark): the download button at rest, progress arcs, focus borders, and busy spinners.
- **Green Tint** (`#D7EFE4` light, `#123C2E` dark): completed-download button fill, focus/navigation containers.

### Neutral
- **Paper** (`#F3F1EB` light, `#0D1110` dark): screen background.
- **Paper Raised** (`#F9F8F4` light, `#141A17` dark): input and media-control surfaces.
- **Paper Muted** (`#EAE7DF` light, `#232B27` dark): avatar tiles, media placeholders, text-only controls.
- **Muted Ink** (`#636861` light, `#A8AFA9` dark): supporting copy, previews, timestamps.
- **Hairline** (`#E0DDD4` light, `#2A322E` dark): dividers between rows and under top bars.

### Error
- **Danger** (`#B3261E` light, `#FFB4AB` dark) and **Danger Tint** (`#F8E3DF` light, `#3A1A17` dark): error banners and failed-download buttons.

### Named Rules
**The One Green Rule.** Signal Green marks the download act, keyboard focus, loading, and active state. It is not a brand wash, not a button color for navigation, and not a decorative highlight. Audit test: if the green were removed, the screen should still read as the same product, minus the download affordance.

**The Paper-and-Ink Rule.** Light screens use ink for primary buttons; dark screens flip that relationship to paper on ink. Never place a green primary button for a non-download action.

## Typography

**Display / Body / Label Fonts:** Roboto (system sans), exposed through the Material 3 type scale. One family keeps the interface native and lets hierarchy come from size, weight, and spacing.

### Hierarchy
- **Headline** (`headlineLarge`, 32sp/40sp, Medium, -0.5sp tracking): the one page title on a home screen (`Chats`).
- **Title** (`titleLarge` 20sp/28sp SemiBold; `titleMedium` 16sp/24sp SemiBold; `titleSmall` 14sp/20sp Medium): top-bar titles, chat names, row labels, empty-state titles.
- **Body** (`bodyLarge` 16sp/24sp; `bodyMedium` 14sp/21sp; `bodySmall` 13sp/19sp): auth instructions, media captions, chat previews, metadata. Supporting copy uses Muted Ink; never pure gray.
- **Label** (`labelLarge` 14sp/20sp Medium; `labelMedium` 12sp/16sp; `labelSmall` 11sp/16sp): buttons, links, timestamps, badges, field labels.

**The Wordmark Exception.** `MOVRA` is the only tracked, all-caps text: `labelLarge`, Bold, 5.2sp letter spacing. Other headings and buttons use sentence case.

## Layout

- Screens fill the window edge to edge and apply system bar and IME insets; content never sits under the status bar, navigation bar, or keyboard.
- Auth content is a single column constrained to 440dp and centered on wide windows. It is vertically scrollable and applies IME padding so the field and button stay reachable.
- Chat list, chat thread, and downloads content are constrained to 720dp and centered on wide windows, so phone layouts do not stretch into unreadable lines on tablets.
- Home padding is 20dp on the sides; list rows and chat media use a 16dp gutter with internal padding on row surfaces.
- Spacing follows a 4dp base: 4, 8, 12, 16, 20, 24, 32, 64. Auth uses 64dp between the wordmark and the first instruction; chat messages use 24dp between items; chat rows use 64dp minimum height.
- Touch targets are at least 48dp; row surfaces are at least 64dp high with 68dp for downloads and audio/file plates.

## Elevation & Depth

There are no drop shadows. Depth comes from tonal surface steps — paper, paper raised, paper muted — and from hairlines under top bars and between list rows. Primary buttons and media tiles are flat.

**The Hairline Rule.** Separate list rows with a `Dp.Hairline` divider inset to the content edge (76dp on chat and download rows, 20dp on the trailing side). Do not add a border and a shadow to the same element.

**The Tonal Rule.** Use Paper Muted for avatar tiles, media placeholders, and audio/document rows; use Paper Raised for the icon well inside those rows. Do not layer a raised card inside another raised card.

## Shapes

A small radius scale keeps the product precise rather than soft:
- `extraSmall` 6dp: duration badges and skeleton bars.
- `small` 10dp: text links and hint containers.
- `medium` 14dp: buttons, fields, inputs, list-row ripples, media tiles, audio/document plates, banners.
- `large` 18dp: reserved for larger surfaces.
- `extraLarge` 24dp: circular download buttons and large icon wells use a true circle/20dp well instead of a pill.

Media tiles clip to 14dp; round video notes clip to a circle. Album items are square tiles in a two-column grid with a 4dp gutter.

## Components

**Buttons.** `MovraButton` is the single filled action: ink fill, paper text, 14dp radius, 52dp height, full width in auth and auto width in empty states. Disabled state uses Paper Muted fill and Muted Ink text. Text links are 48dp-high `TextButton`s in Muted Ink.

**Inputs.** `AuthField` is a single-line `OutlinedTextField` with a 14dp radius, transparent fill, Hairline unfocused border, and Signal Green focused border, label, and cursor. Text is `bodyLarge`. Done on the keyboard submits when the form is valid; submit clears focus and hides the keyboard.

**Top bars.** The home top bar pairs the tracked wordmark with a text `Downloads` action (download glyph + label) and a 48dp log-out icon button. Chat and Downloads top bars use a 48dp back button, a 20sp title, and a hairline below. Top bars consume status bar insets.

**Chat rows.** A 44dp Paper Muted tile (14dp radius) holds the first letter of the chat name. The title is `titleMedium`; the date is `labelSmall` in Muted Ink; the preview is `bodyMedium` in Muted Ink with a single-line ellipsis. Rows ripple inside a 14dp rounded clip.

**Media messages.** No chat bubbles. A message is a column up to 360dp wide: a flush media plate, optional caption in `bodyLarge`, then a footer with timestamp and the 48dp download button. Incoming messages align to the text start; outgoing messages align to the end. Photos use a 4:3 plate, videos 16:9, round notes a 200dp circle; voice, audio, and documents use a Paper Muted horizontal plate with a Paper Raised icon well. Albums use a two-column grid; tapping a tile downloads it if needed and opens it in the full-screen viewer, where the download button lives.

**Signature component — Download button.** A 48dp circle carrying a spoken label and 48dp target. In the full-screen image and video viewers it sits top-right beside the close disc, in the same quiet ink scrim style with a white download glyph; tapping saves the file to DCIM/MOVRA again, showing a spinner then a check. Audio/document rows keep it in the message footer.
- Idle/cancelled: translucent ink disc with a hairline white border, white download glyph.
- Queued: same disc with a centered white spinner; tap cancels.
- Downloading: same shell, white progress arc with tabular percent label; tap cancels.
- Done: paper disc, ink check glyph; tap saves again.
- Failed: Danger Tint fill, Danger retry glyph; tap retries, and the error text sits beside the timestamp.

**Media plates.** Placeholder art is an authored line icon plus a short label (Photo, Video, Media, Sticker) on Paper Muted. Duration badges are solid ink scrim chips with white `labelSmall` text at the bottom-right (bottom-center for round notes). Loaded images and video posters keep their own aspect ratio and are never cropped (`ContentScale.Fit`); loaded stickers sit directly on the bubble and animated formats loop.

**Empty and loading states.** Empty states use a 64dp rounded icon well, a `titleMedium` heading, one short `bodyMedium` sentence, and an optional filled action. Loading uses static Paper Muted skeleton rows or media plates; no full-screen spinner.

**Error states.** Inline errors use a 14dp Danger Tint banner with an alert glyph, `bodySmall` copy, and a Retry text action. Full-page errors reuse the empty-state layout with an alert icon and a `Try again` button.

**Download rows.** A 44dp Paper Muted icon tile keyed to file type (image, video, audio, file), a `titleSmall` name that may wrap to two lines, a `bodySmall` metadata line (`size · date`), and a chevron. The row opens the saved file.

## Do's and Don'ts

### Do:
- **Do** keep Signal Green for downloads, progress, completion, focus, and active/loading states only.
- **Do** use Muted Ink tinted from the neutral family for secondary text — never pure gray.
- **Do** keep media flush on the background with no chat bubble, caption in `bodyLarge`, and the timestamp in the footer.
- **Do** keep every touch target at least 48dp and every list row at least 64dp high.
- **Do** use hairlines and tonal paper steps for structure; keep shadows at zero.
- **Do** use the authored `MovraIcon` set for all icons; placeholders use the same 2dp round-cap line language.
- **Do** keep the tracked uppercase wordmark as the only loud lettering.

### Don't:
- **Don't** use gradients, glass, blur, glows, or drop shadows.
- **Don't** add a green banner, green heading, or green primary button for a non-download action.
- **Don't** put chat bubbles, cards, or shadows around media messages.
- **Don't** paint every surface with the same radius; use the 6/10/14/18/24 scale by role.
- **Don't** use emoji, Unicode glyphs (`✓`, `↓`, `…` as icons), or icon-pack symbols in place of `MovraIcon`. Textual ellipses inside progress labels are data, not iconography.
- **Don't** use a spinner for full-screen loads; use skeleton rows or plates.
- **Don't** show an action that does nothing; error banners either retry a real call or show the message alone.
