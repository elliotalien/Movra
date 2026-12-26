---
name: MOVRA for Android
description: X.com Lights Out — crisp, razor-clean pure OLED black minimalism with hairline dividers, high-contrast white capsules, and X Blue interactive accents.
colors:
  background: "#000000"
  surface: "#16181C"
  surface-variant: "#202327"
  surface-container-lowest: "#000000"
  surface-container-low: "#0F1114"
  surface-container: "#16181C"
  surface-container-high: "#1D1F23"
  surface-container-highest: "#202327"
  primary: "#EFF3F4"
  on-primary: "#0F1419"
  primary-container: "#202327"
  on-primary-container: "#E7E9EA"
  secondary: "#71767B"
  on-secondary: "#000000"
  secondary-container: "#202327"
  on-secondary-container: "#E7E9EA"
  tertiary: "#1D9BF0"
  on-tertiary: "#FFFFFF"
  tertiary-container: "#0C2B42"
  on-tertiary-container: "#8ED0F9"
  on-background: "#E7E9EA"
  on-surface: "#E7E9EA"
  on-surface-variant: "#71767B"
  outline: "#3E4144"
  outline-variant: "#2F3336"
  error: "#F4212E"
  on-error: "#FFFFFF"
  error-container: "#330C10"
  on-error-container: "#FFB3B8"
  success: "#00BA7C"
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
    backgroundColor: "{colors.surface}"
    border: "0.5dp #2F3336"
    rounded: "24px"
  glass-pill:
    backgroundColor: "{colors.surface-variant}"
    selectedBackgroundColor: "{colors.tertiary-container}"
    selectedBorder: "1dp #1D9BF0"
    rounded: "{rounded.full}"
  glass-orb:
    backgroundColor: "{colors.surface}"
    border: "0.75dp #2F3336"
    rounded: "{rounded.full}"
    size: "48px"
  download-button-idle:
    backgroundColor: "#000000AD"
    border: "1dp #FFFFFF38"
    textColor: "#FFFFFF"
    rounded: "{rounded.full}"
    size: "48px"
  download-button-done:
    backgroundColor: "#00BA7C2E"
    border: "1dp #00BA7C"
    textColor: "{colors.success}"
    rounded: "{rounded.full}"
    size: "48px"
  download-button-failed:
    backgroundColor: "{colors.error-container}"
    textColor: "{colors.error}"
    rounded: "{rounded.full}"
    size: "48px"
  floating-button:
    backgroundColor: "{colors.tertiary}"
    iconColor: "#FFFFFF"
    rounded: "{rounded.full}"
    discSize: "56px"
    touchTarget: "64px"
---

# Design System: MOVRA for Android

## Overview

**Creative North Star: "X.com Lights Out"**

MOVRA uses X.com's razor-clean Lights Out OLED dark aesthetic. The canvas is pure `#000000` black with zero ambient radial pools and zero glossy sheen gradients. Structure comes strictly from flat elevated cards (`#16181C`), raised input/pill fills (`#202327`), and crisp hairline borders (`#2F3336`). Primary actions stand out as solid high-contrast white capsules (`#EFF3F4` fill with `#0F1419` bold label text), while interactive accents and the floating action button use X Blue (`#1D9BF0`).

**Key Characteristics:**
- Pure OLED black canvas (`#000000`), always dark (`isAppearanceLightStatusBars = false`, `isAppearanceLightNavigationBars = false`).
- Flat elevated surfaces (`#16181C`) and raised pills/inputs (`#202327`) separated by crisp `0.5dp–1dp` `#2F3336` hairlines.
- Zero ambient gradients, zero specular sheen overlays, zero glossy rims.
- High-contrast `#E7E9EA` primary text and `#71767B` muted secondary text & icons.
- X Blue (`#1D9BF0`) brand/interactive accent with `#0C2B42` container and `#8ED0F9` text.
- Semantic status colors: Success `#00BA7C`, Error `#F4212E` (`#330C10` container, `#FFB3B8` text).
- Tactile spring press scaling (`0.93f–0.96f`, `DampingRatioNoBouncy`, `StiffnessMedium`) + `CLOCK_TICK` haptic feedback.

## Colors

### Primary & Text
- **Primary Button (`#EFF3F4`)**: Solid capsule primary buttons with **On Primary (`#0F1419`)** bold label text.
- **High-Emphasis Text (`#E7E9EA`)**: Titles, active text, primary icons.
- **Muted / Secondary (`#71767B`)**: Supporting copy, previews, timestamps, inactive icons.

### Tertiary (X Blue)
- **X Blue (`#1D9BF0`)**: Floating action button, download progress arc, selected pill border, interactive accents.
- **Tertiary Container (`#0C2B42`)**: Selected pill background fill.
- **On Tertiary Container (`#8ED0F9`)**: High-contrast text inside selected pills and X Blue containers.

### Lights Out Surfaces
- **Background (`#000000`)**: Pure OLED black canvas, also applied to the cold-launch window in `Theme.Movra`.
- **Surface (`#16181C`)** & container ramp: `Lowest #000000` → `Low #0F1114` → `Default #16181C` → `High #1D1F23` → `Highest #202327`.
- **Outline (`#3E4144`)** / **Outline Variant (`#2F3336`)**: Structural hairline dividers and borders.

### Semantic
- **Success (`#00BA7C`)**: Completed download check and border (`18%` alpha fill).
- **Error (`#F4212E`)**, **Error Container (`#330C10`)**, **On Error Container (`#FFB3B8`)**: Error banners and failed-download retry orbs.

## Typography

**Font Family:** System sans (`Roboto`), exposed through the Material 3 type scale with tabular numerals (`tnum`) on all label styles.
- **Headline**: `32sp/40sp` (`-0.6sp`), `28sp/36sp` (`-0.45sp`), `24sp/32sp` (`-0.35sp`)
- **Title**: `20sp/28sp` SemiBold, `16sp/24sp` SemiBold, `14sp/20sp` Medium
- **Body**: `16sp/24sp`, `14sp/21sp`, `13sp/19sp`
- **Label**: `14sp/20sp`, `12sp/16sp`, `11sp/16sp` (`tnum`)

**Wordmark:** `MOVRA` in tracked uppercase (`labelLarge`, Bold, `5.2sp` letter spacing) followed by a `4dp` dot.

## Surface & Control Primitives (`ui/components/LiquidGlass.kt`)

All public composable signatures remain backwards-compatible, re-skinned to flat Lights Out geometry:

1. **`LiquidGlassBackdrop`**: Solid pure `#000000` OLED background.
2. **`LiquidGlassSurface`**: Flat `#16181C` surface (`RoundedCornerShape(24.dp)` default) with a crisp `0.5dp` `#2F3336` border.
3. **`LiquidGlassPill`**: Flat `CircleShape` capsule — unselected `#202327` with `0.5dp` `#2F3336` border; selected `#0C2B42` with `1dp` `#1D9BF0` border. Spring press scale (`0.95f`) + `CLOCK_TICK` haptic when clickable.
4. **`LiquidGlassOrb`**: Flat circular button (`48dp` default, `#16181C` fill, `0.75dp` `#2F3336` border), spring press scale (`0.93f`), and `CLOCK_TICK` haptic feedback.

## Components

- **`MovraButton`**: Solid capsule (`CircleShape`, `52dp` min height). `#EFF3F4` fill, `#0F1419` bold label text, flat (no sheen/shadow/border), spring press (`0.96f`), and `CLOCK_TICK` haptic.
- **`MovraEmptyState`**: Centered `64dp` circle well (`#16181C`, `1dp` `#2F3336` border), `titleMedium` heading, `bodyMedium` description, and optional `MovraButton` CTA.
- **`MovraErrorBanner`**: Flat `#330C10` banner (`RoundedCornerShape(16.dp)`) with `1dp` `#F4212E` @ `40%` border, alert icon, message, and Retry action.
- **`MovraDownloadButton`**: Crisp flat `48dp` circular overlay button on top of media plates:
  - Idle: translucent `#000000` @ `68%` fill, `1dp` white/`22%` border, white download arrow.
  - Queued: `#1D9BF0` `MovraSpinner`.
  - Downloading: `#1D9BF0` progress arc over white/`25%` track with white tabular percent text.
  - Done: `#00BA7C` @ `18%` fill with `1dp` `#00BA7C` border and check glyph.
  - Failed: `#330C10` fill with `1dp` `#F4212E` @ `50%` border and retry glyph.
  - Interaction: spring press (`0.93f`) + `CLOCK_TICK` haptic.
- **`MovraFloatingButton`**: Solid X Blue (`#1D9BF0`) floating action button — `56dp` `CircleShape` inside a `64dp` touch target, pure `#FFFFFF` icon, subtle `4dp` shadow, spring press (`0.93f`) + `CLOCK_TICK` haptic.

## Elevation & Motion

- **Depth**: Flat surfaces with hairline `#2F3336` borders; subtle `4dp` shadow only on the floating action button (`MovraFloatingButton`).
- **Press Physics**: `spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMedium)` scaling to `0.93f` (orbs/FAB), `0.95f` (pills), `0.96f` (primary capsule buttons).
- **Color Transitions**: `tween(180ms, FastOutSlowInEasing)` for state shifts; `tween(220ms, FastOutSlowInEasing)` for download arc sweep.
- **Haptics**: `HapticFeedbackConstants.CLOCK_TICK` on interactive presses.

## Shapes

- `extraSmall`: `8dp`
- `small`: `12dp`
- `medium`: `18dp`
- `large`: `22dp`
- `extraLarge`: `28dp`
- Pills, primary buttons, download buttons, and FAB: `CircleShape`.

## Do's and Don'ts

### Do:
- **Do** keep the canvas pure OLED black (`#000000`) with light status/navigation bar appearance disabled — including in `Theme.Movra`.
- **Do** use hairline `#2F3336` borders (`0.5dp–1dp`) to separate cards and interactive pills.
- **Do** use solid `#EFF3F4` capsule buttons with `#0F1419` bold text for primary CTAs and `#1D9BF0` for the floating action button and active accents.
- **Do** keep touch targets `>= 48dp` and text contrast `>= 4.5:1`.

### Don't:
- **Don't** add ambient radial pools, glossy top-sheen gradients, or drop shadows on cards.
- **Don't** flood large surfaces with solid `#1D9BF0`; reserve X Blue for interactive accents, selected borders, progress arcs, and the FAB.
- **Don't** break existing public composable signatures in `LiquidGlass.kt` or `MovraComponents.kt`.
