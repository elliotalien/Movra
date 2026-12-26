---
name: MOVRA for Android
description: Obsidian Dark × Liquid Glass — a neutral deep-charcoal atmospheric instrument with luminous translucent glass controls and an emerald accent.
colors:
  background: "#070709"
  surface: "#121216"
  surface-container-lowest: "#050507"
  surface-container-low: "#101014"
  surface-container: "#16161B"
  surface-container-high: "#1E1E24"
  surface-container-highest: "#26262E"
  primary: "#F5F5F7"
  on-primary: "#0C0C0F"
  primary-container: "#23232A"
  on-primary-container: "#F7F7FA"
  secondary: "#C4C4CC"
  on-secondary: "#16161B"
  secondary-container: "#222229"
  on-secondary-container: "#EAEAF0"
  tertiary: "#30D158"
  on-tertiary: "#04220D"
  tertiary-container: "#132E1C"
  on-tertiary-container: "#B8F5C8"
  on-surface: "#F5F5F7"
  on-surface-variant: "#9E9EA8"
  outline: "#3A3A44"
  outline-variant: "#26262E"
  error: "#FF453A"
  on-error: "#5C0A08"
  error-container: "#3A1514"
  on-error-container: "#FFDAD8"
  ambient-top-pool: "#1E2028"
  ambient-bottom-pool: "#161820"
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
    backgroundColor: "#18181EA3"
    border: "0.85dp directional gradient rim"
    rounded: "24px"
  glass-pill:
    backgroundColor: "#1C1C2399"
    selectedBackgroundColor: "#132E1CDB"
    rounded: "{rounded.full}"
  glass-orb:
    backgroundColor: "#1E1E25C7"
    rounded: "{rounded.full}"
    size: "48px"
  download-button-idle:
    backgroundColor: "#18181EA8"
    textColor: "#FFFFFF"
    rounded: "{rounded.full}"
    size: "48px"
  download-button-done:
    backgroundColor: "#132E1CCC"
    textColor: "{colors.tertiary}"
    rounded: "{rounded.full}"
    size: "48px"
  download-button-failed:
    backgroundColor: "#3A1514C7"
    textColor: "{colors.error}"
    rounded: "{rounded.full}"
    size: "48px"
  floating-button:
    backgroundColor: "#1E1E25D1"
    rounded: "{rounded.full}"
    discSize: "56px"
    touchTarget: "64px"
---

# Design System: MOVRA for Android

## Overview

**Creative North Star: "Obsidian Dark × Liquid Glass"**

MOVRA blends the optical clarity and tactile floating geometry of Liquid Glass with a neutral deep-charcoal Obsidian Dark theme. The canvas is an always-dark atmospheric void (`#070709`) lifted by ultra-soft radial slate light pools (`#1E2028`, `#161820`), giving translucent glass surfaces subtle cool luminance to refract. Controls float as crisp capsules and circular orbs with specular top-edge catchlights, directional `0.85dp` gradient rims, spring press physics, and `CLOCK_TICK` haptics.

**Key Characteristics:**
- Always-dark neutral obsidian palette (`#070709` base, `#121216`–`#26262E` surfaces).
- High-contrast white-silver typography (`#F5F5F7`, `>= 4.5:1` contrast).
- One luminous emerald accent (`#30D158`) with a deep emerald container (`#132E1C`) reserved for active states, download progress, completion checks, and subtle rim glints.
- Pure Jetpack Compose Liquid Glass primitives (API 29+, zero third-party dependencies).
- Capsule (`CircleShape`) and squircle geometry (`20–28dp`).
- Specular top-edge sheen + directional gradient rims (`0.85dp`) rather than flat borders.
- Spring press scaling (`0.93f–0.96f`, `DampingRatioNoBouncy`, `StiffnessMedium`) + `CLOCK_TICK` haptic feedback.

## Colors

### Primary & Text
- **White Silver (`#F5F5F7`)**: Primary buttons, primary text, active titles, key icons.
- **On Primary (`#0C0C0F`)**: Text and glyphs inside white-silver capsule buttons.
- **Secondary (`#C4C4CC`)** & **Muted Text (`#9E9EA8`)**: Supporting copy, previews, timestamps, inactive icons.

### Tertiary (Emerald)
- **Emerald (`#30D158`)**: Download progress arcs, completed download check, active pill glints, focused states.
- **Emerald Container (`#132E1C`)**: Completed download glass tint and selected pill base.
- **On Tertiary Container (`#B8F5C8`)**: High-contrast mint-white text over emerald-tinted glass.

### Obsidian Surfaces
- **Background (`#070709`)**: Deep atmospheric canvas, also applied to the cold-launch window in `Theme.Movra` so startup begins pure obsidian with zero flash.
- **Surface (`#121216`)** & container ramp: `Lowest #050507` → `Low #101014` → `Default #16161B` → `High #1E1E24` → `Highest #26262E`.
- **Ambient Light Pools**: Top-end `#1E2028` @ `28%` alpha; bottom-start `#161820` @ `22%` alpha.
- **Outline (`#3A3A44`)** / **Outline Variant (`#26262E`)**: Structural hairlines where glass rims aren't used.

### Error
- **Error (`#FF453A`)** and **Error Container (`#3A1514`)**: Red-tinted error glass banners and failed-download retry orbs.

## Typography

**Font Family:** System sans (`Roboto`), exposed through the Material 3 type scale with tabular numerals (`tnum`) on all label styles.
- **Headline**: `32sp/40sp` (`-0.6sp`), `28sp/36sp` (`-0.45sp`), `24sp/32sp` (`-0.35sp`)
- **Title**: `20sp/28sp` SemiBold, `16sp/24sp` SemiBold, `14sp/20sp` Medium
- **Body**: `16sp/24sp`, `14sp/21sp`, `13sp/19sp`
- **Label**: `14sp/20sp`, `12sp/16sp`, `11sp/16sp` (`tnum`)

**Wordmark:** `MOVRA` in tracked uppercase (`labelLarge`, Bold, `5.2sp` letter spacing) followed by a `4dp` white-silver dot.

## Liquid Glass Primitives (`ui/components/LiquidGlass.kt`)

All primitives are pure Jetpack Compose (API 29+):

1. **`LiquidGlassBackdrop`**: `#070709` base with two radial ambient slate pools (`AmbientTopPool`, `AmbientBottomPool`) drawn via `drawBehind`. Provides soft cool luminance behind translucent controls.
2. **`LiquidGlassSurface`**: Layered translucent container (`RoundedCornerShape(24.dp)` default) with tinted glass fill (`#18181E` @ `64%`), vertical top-sheen specular highlight over the upper 42%, and a directional `0.85dp` gradient rim (`SpecularWhite` catchlight top-left fading to `RimNeutralTint` bottom-right).
3. **`LiquidGlassPill`**: `CircleShape` capsule with directional specular rim, smooth animated emerald/obsidian selected state (`#132E1C` @ `86%` with `#30D158` rim glint), and spring press scale (`0.95f`) + `CLOCK_TICK` haptic when clickable.
4. **`LiquidGlassOrb`**: Circular floating glass button (`48dp` default) with top specular crescent, directional `0.85dp` gradient rim, spring press scale (`0.93f`), and `CLOCK_TICK` haptic feedback.

## Components

- **`MovraButton`**: Crisp `CircleShape` capsule luminous button (`52dp` min height). White-silver fill with top specular sheen, directional rim, spring press (`0.96f`), and `CLOCK_TICK` haptic.
- **`MovraEmptyState`**: Centered `72dp` Liquid Glass orb icon well, `titleMedium` heading, `bodyMedium` description, and optional `MovraButton` CTA.
- **`MovraErrorBanner`**: Error-tinted Liquid Glass container (`RoundedCornerShape(20.dp)`) with directional error rim, alert icon, message, and Retry action.
- **`MovraDownloadButton`**: Refractive `48dp` Liquid Glass orb on top of media plates:
  - Idle: translucent dark glass (`#18181E` @ `66%`), top crescent sheen, directional white rim, white download arrow.
  - Queued: emerald `MovraSpinner`.
  - Downloading: smooth animated emerald (`#30D158`) progress arc over translucent white track with tabular percent text.
  - Done: emerald-tinted obsidian glass disc (`#132E1C` @ `80%`) with emerald rim and luminous emerald check glyph.
  - Failed: error-tinted glass disc with retry glyph.
  - Interaction: spring press (`0.93f`) + `CLOCK_TICK` haptic.
- **`MovraFloatingButton`**: Floating Liquid Glass orb — `56dp` translucent glass disc inside a `64dp` touch target, soft offset shadow (`10dp` elevation), directional specular top catchlight + `0.85dp` rim, spring press (`0.93f`) + `CLOCK_TICK` haptic.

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
- **Do** keep the canvas always dark (`#070709`) with light status/navigation bar appearance disabled — including in the launch theme (`Theme.Movra`).
- **Do** reserve Emerald (`#30D158`) for downloads, progress, completion, selected glass states, and subtle rim glints.
- **Do** use `LiquidGlassSurface`, `LiquidGlassPill`, and `LiquidGlassOrb` for floating chrome and interactive controls.
- **Do** keep touch targets `>= 48dp` and text contrast `>= 4.5:1`.
- **Do** pair tactile spring scale animations with `CLOCK_TICK` haptics on interactive glass controls.

### Don't:
- **Don't** introduce third-party blur/glass libraries; keep everything pure Compose API 29+.
- **Don't** flood large surfaces with solid emerald; keep glass dark and translucent so `#F5F5F7` type reads effortlessly.
- **Don't** skip specular catchlights or directional rims on glass surfaces — they are what distinguish Liquid Glass from flat translucent cards.
- **Don't** mix warm/tinted legacy accents into neutral obsidian chrome.
