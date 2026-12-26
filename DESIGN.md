---
name: MOVRA for Android
description: Dark Blood × Liquid Glass — an obsidian-oxblood atmospheric instrument with luminous translucent glass controls and a blood crimson accent.
colors:
  background: "#080406"
  surface: "#140B0E"
  surface-container-lowest: "#060305"
  surface-container-low: "#11080B"
  surface-container: "#170C10"
  surface-container-high: "#201217"
  surface-container-highest: "#29181E"
  primary: "#F6EFF0"
  on-primary: "#14080B"
  primary-container: "#2C171D"
  on-primary-container: "#FAF3F4"
  secondary: "#CFB8BC"
  on-secondary: "#1E1014"
  secondary-container: "#2B171D"
  on-secondary-container: "#F0E1E3"
  tertiary: "#E03C4E"
  on-tertiary: "#FFF5F6"
  tertiary-container: "#3F111A"
  on-tertiary-container: "#FFD6DA"
  on-surface: "#F6EFF0"
  on-surface-variant: "#B5A3A7"
  outline: "#5C3D45"
  outline-variant: "#362127"
  error: "#FF6B73"
  on-error: "#5C0A13"
  error-container: "#471219"
  on-error-container: "#FFDAD9"
  ambient-crimson-pool: "#3D0E1B"
  ambient-oxblood-pool: "#280912"
typography:
  headline-large:
    fontFamily: "Roboto, sans-serif"
    fontSize: "32sp"
    fontWeight: 500
    lineHeight: "40sp"
    letterSpacing: "-0.6sp"
  headline-medium:
    fontFamily: "Roboto, sans-serif"
    fontSize: "28sp"
    fontWeight: 500
    lineHeight: "36sp"
    letterSpacing: "-0.45sp"
  title-large:
    fontFamily: "Roboto, sans-serif"
    fontSize: "20sp"
    fontWeight: 600
    lineHeight: "28sp"
    letterSpacing: "-0.25sp"
  title-medium:
    fontFamily: "Roboto, sans-serif"
    fontSize: "16sp"
    fontWeight: 600
    lineHeight: "24sp"
    letterSpacing: "-0.15sp"
  title-small:
    fontFamily: "Roboto, sans-serif"
    fontSize: "14sp"
    fontWeight: 500
    lineHeight: "20sp"
    letterSpacing: "-0.05sp"
  body-large:
    fontFamily: "Roboto, sans-serif"
    fontSize: "16sp"
    fontWeight: 400
    lineHeight: "24sp"
    letterSpacing: "0.05sp"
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
    letterSpacing: "0.15sp"
  label-medium:
    fontFamily: "Roboto, sans-serif"
    fontSize: "12sp"
    fontWeight: 500
    lineHeight: "16sp"
    letterSpacing: "0.25sp"
  label-small:
    fontFamily: "Roboto, sans-serif"
    fontSize: "11sp"
    fontWeight: 500
    lineHeight: "16sp"
    letterSpacing: "0.35sp"
rounded:
  xs: "8px"
  sm: "12px"
  md: "18px"
  lg: "22px"
  xl: "28px"
  full: "9999px"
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
    backgroundColor: "{colors.primary}"
    textColor: "{colors.on-primary}"
    typography: "{typography.label-large}"
    rounded: "{rounded.full}"
    height: "52px"
  glass-surface:
    backgroundColor: "#1F11169E"
    border: "0.85dp directional gradient rim"
    rounded: "24px"
  glass-pill:
    backgroundColor: "#1F111699"
    selectedBackgroundColor: "#47141ED1"
    rounded: "{rounded.full}"
  glass-orb:
    backgroundColor: "#221318B3"
    rounded: "{rounded.full}"
    size: "48px"
  download-button-idle:
    backgroundColor: "#1A0D12A8"
    textColor: "#FFF5F6"
    rounded: "{rounded.full}"
    size: "48px"
  download-button-done:
    backgroundColor: "#3F111ACC"
    textColor: "{colors.tertiary}"
    rounded: "{rounded.full}"
    size: "48px"
  download-button-failed:
    backgroundColor: "#471219C7"
    textColor: "{colors.error}"
    rounded: "{rounded.full}"
    size: "48px"
  floating-button:
    backgroundColor: "#221318B8"
    rounded: "{rounded.full}"
    discSize: "56px"
    touchTarget: "64px"
---

# Design System: MOVRA for Android

## Overview

**Creative North Star: "Dark Blood × Liquid Glass"**

MOVRA blends the optical clarity and tactile floating geometry of iOS 26 Liquid Glass with a deep obsidian-oxblood dark theme. The canvas is an always-dark atmospheric void (`#080406`) warmed by ultra-soft radial crimson light pools (`#3D0E1B`, `#280912`), giving translucent glass surfaces subtle luminance to refract. Controls float as crisp capsules and circular orbs with specular top-edge catchlights, directional `0.85dp` gradient rims, spring press physics, and `CLOCK_TICK` haptics.

**Key Characteristics:**
- Always-dark obsidian-oxblood palette (`#080406` base, `#140B0E` surface).
- High-contrast bone-ivory typography (`#F6EFF0`, `>= 4.5:1` contrast).
- One luminous blood crimson accent (`#E03C4E`) reserved for active states, download progress, completion checks, and subtle rim glints.
- Pure Jetpack Compose Liquid Glass primitives (API 29+, zero third-party dependencies).
- Capsule (`CircleShape`) and squircle geometry (`20–28dp`).
- Specular top-edge sheen + directional gradient rims (`0.85dp`) rather than flat borders.
- Spring press scaling (`0.93f–0.96f`, `DampingRatioNoBouncy`, `StiffnessMedium`) + `CLOCK_TICK` haptic feedback.

## Colors

### Primary & Text
- **Bone Ivory (`#F6EFF0`)**: Primary buttons, primary text, active titles, key icons.
- **On Primary (`#14080B`)**: Text and glyphs inside bone-ivory capsule buttons.
- **Secondary (`#CFB8BC`)** & **Muted Bone (`#B5A3A7`)**: Supporting copy, previews, timestamps, inactive icons.

### Tertiary (Blood Crimson)
- **Blood Crimson (`#E03C4E`)**: Download progress arcs, completed download check, active pill glints, focused states.
- **Oxblood Container (`#3F111A`)**: Completed download glass tint and selected pill base.
- **On Tertiary Container (`#FFD6DA`)**: High-contrast rose-white text over crimson-tinted glass.

### Obsidian Surfaces
- **Background (`#080406`)**: Deep atmospheric canvas.
- **Surface (`#140B0E`)** & container ramp: `Lowest #060305` → `Low #11080B` → `Default #170C10` → `High #201217` → `Highest #29181E`.
- **Ambient Light Pools**: Top-end `#3D0E1B` @ `28%` alpha; bottom-start `#280912` @ `22%` alpha.
- **Outline (`#5C3D45`)** / **Outline Variant (`#362127`)**: Structural hairlines where glass rims aren't used.

### Error
- **Error (`#FF6B73`)** and **Error Container (`#471219`)**: Crimson-tinted error glass banners and failed-download retry orbs.

## Typography

**Font Family:** System sans (`Roboto`), exposed through the Material 3 type scale with tabular numerals (`tnum`) on all label styles.
- **Headline**: `32sp/40sp` (`-0.6sp`), `28sp/36sp` (`-0.45sp`), `24sp/32sp` (`-0.35sp`)
- **Title**: `20sp/28sp` SemiBold, `16sp/24sp` SemiBold, `14sp/20sp` Medium
- **Body**: `16sp/24sp`, `14sp/21sp`, `13sp/19sp`
- **Label**: `14sp/20sp`, `12sp/16sp`, `11sp/16sp` (`tnum`)

**Wordmark:** `MOVRA` in tracked uppercase (`labelLarge`, Bold, `5.2sp` letter spacing) followed by a `4dp` bone-ivory dot.

## Liquid Glass Primitives (`ui/components/LiquidGlass.kt`)

All primitives are pure Jetpack Compose (API 29+):

1. **`LiquidGlassBackdrop`**: `#080406` base with two radial ambient crimson/oxblood pools drawn via `drawBehind`. Provides soft background luminance behind translucent controls.
2. **`LiquidGlassSurface`**: Layered translucent container (`RoundedCornerShape(24.dp)` default) with tinted glass fill (`#1F1116` @ `62%`), vertical top-sheen specular highlight over the upper 42%, and a directional `0.85dp` gradient rim (bright rose-white catchlight top-left fading to subtle crimson glint bottom-right).
3. **`LiquidGlassPill`**: `CircleShape` capsule with directional specular rim, smooth animated crimson/oxblood selected state (`#47141E` @ `82%`), and spring press scale (`0.95f`) + `CLOCK_TICK` haptic when clickable.
4. **`LiquidGlassOrb`**: Circular floating glass button (`48dp` default) with top specular crescent, directional `0.85dp` gradient rim, spring press scale (`0.93f`), and `CLOCK_TICK` haptic feedback.

## Components

- **`MovraButton`**: Crisp `CircleShape` capsule luminous button (`52dp` min height). Bone-ivory fill with top specular sheen, directional rim, spring press (`0.96f`), and `CLOCK_TICK` haptic.
- **`MovraEmptyState`**: Centered `72dp` Liquid Glass orb icon well, `titleMedium` heading, `bodyMedium` description, and optional `MovraButton` CTA.
- **`MovraErrorBanner`**: Crimson-tinted Liquid Glass container (`RoundedCornerShape(20.dp)`) with directional error rim, alert icon, message, and Retry action.
- **`MovraDownloadButton`**: Refractive `48dp` Liquid Glass orb on top of media plates:
  - Idle: translucent dark glass (`#1A0D12` @ `66%`), top crescent sheen, directional white rim, bone-white download arrow.
  - Queued: blood-crimson `MovraSpinner`.
  - Downloading: smooth animated blood-crimson (`#E03C4E`) progress arc over translucent white track with tabular percent text.
  - Done: oxblood-glass disc (`#3F111A` @ `80%`) with crimson rim and luminous crimson check glyph.
  - Failed: crimson-error glass tint with retry glyph.
  - Interaction: spring press (`0.93f`) + `CLOCK_TICK` haptic.
- **`MovraFloatingButton`**: Floating iOS 26 Liquid Glass orb — `56dp` translucent glass disc inside a `64dp` touch target, soft offset shadow (`10dp` elevation), directional specular top catchlight + `0.85dp` rim, spring press (`0.93f`) + `CLOCK_TICK` haptic.

## Elevation & Motion

- **Depth**: Layered translucency, directional `0.85dp` gradient rims, specular top catchlights, and soft ambient shadows only on truly floating orbs (`MovraFloatingButton`).
- **Press Physics**: `spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)` scaling to `0.93f` (orbs), `0.95f` (pills), `0.96f` (primary capsule buttons).
- **Color Transitions**: `tween(180ms, FastOutSlowInEasing)` for state shifts; `tween(220ms, FastOutSlowInEasing)` for download arc sweep.
- **Haptics**: `HapticFeedbackConstants.CLOCK_TICK` on interactive presses.

## Shapes

- `extraSmall`: `8dp`
- `small`: `12dp`
- `medium`: `18dp`
- `large`: `22dp`
- `extraLarge`: `28dp`
- Pills, primary buttons, download orbs, and floating orbs: `CircleShape`.

## Do's and Don'ts

### Do:
- **Do** keep the canvas always dark (`#080406`) with light status/navigation bar appearance disabled.
- **Do** reserve Blood Crimson (`#E03C4E`) for downloads, progress, completion, selected glass states, and subtle rim glints.
- **Do** use `LiquidGlassSurface`, `LiquidGlassPill`, and `LiquidGlassOrb` for floating chrome and interactive controls.
- **Do** keep touch targets `>= 48dp` and text contrast `>= 4.5:1`.
- **Do** pair tactile spring scale animations with `CLOCK_TICK` haptics on interactive glass controls.

### Don't:
- **Don't** introduce third-party blur/glass libraries; keep everything pure Compose API 29+.
- **Don't** flood large surfaces with solid crimson; keep glass dark and translucent so bone-ivory type reads effortlessly.
- **Don't** skip specular catchlights or directional rims on glass surfaces — they are what distinguish Liquid Glass from flat translucent cards.
- **Don't** use pure gray neutrals; tint all neutrals subtly toward oxblood/rose.
