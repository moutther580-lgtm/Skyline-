---
name: "SkyVoice — High-Contrast Audio-First Flight UI"
description: "Android Material 3 dark high-contrast design system for blind and low-vision audio-first flight simulation, built around a single-column reading order, 48dp+ touch targets, visible text labels on every control, and 200% font-scaling resilience."
---

## Overview

SkyVoice is an Android audio-first flight simulator designed from the ground up for blind and low-vision players. Its visual interface serves low-vision pilots, sighted instructors, and screen-reader users alike with a calm, ultra-high-contrast Material 3 dark aesthetic.

- **Brand Personality:** Grounded, authoritative, and calm—like a well-instrumented night flight deck.
- **Target Audience:** Blind and low-vision Android players using TalkBack or Jieshuo in menus, and app TTS + earcons in cockpit flight mode.
- **Design Style:** High-Contrast Material 3 Dark Utility. Every screen follows a strict single-column vertical list in logical reading order: one clear top heading, focused interactive cards or controls, and a persistent Back button at the bottom.

## Colors

The palette anchors on deep night-sky navy (`#0B1220`) and cockpit slate (`#16213A`) paired with pure white (`#FFFFFF`) typography and high-luminance amber (`#FFC857`) for primary actions. Status is never conveyed by color alone—every semantic state pairs color with an explicit text label and a distinct icon.

- **Background (`#0B1220`):** Primary app canvas for all menu and planning screens.
- **Surface (`#16213A`):** Primary card and list-item container surface.
- **Primary (`#FFC857`):** High-visibility aviation amber for primary actions, active focus rings, and key flight controls.
- **Success (`#5EE6A8`):** Mint green for verified checks, cleared checklists, and positive flight scores.
- **Danger (`#FF6B6B`):** Coral red for critical warnings, overdue weather alerts, and destructive actions like account deletion.
- **Cockpit Black (`#000000`):** True OLED black keep-awake canvas reserved exclusively for the active Cockpit Flight Mode.

```yaml
colors:
  background: "#0B1220"
  on-background: "#FFFFFF"
  surface: "#16213A"
  on-surface: "#FFFFFF"
  surface-container: "#25304A"
  on-surface-container: "#FFFFFF"
  surface-variant: "#101B34"
  on-surface-variant: "#BBC6E7"
  primary: "#FFC857"
  on-primary: "#261900"
  primary-container: "#412D00"
  on-primary-container: "#FFEFD6"
  success: "#5EE6A8"
  on-success: "#002113"
  success-container: "#003823"
  on-success-container: "#BFFFDA"
  danger: "#FF6B6B"
  on-danger: "#410006"
  danger-container: "#68000F"
  on-danger-container: "#FFDAD8"
  outline: "#616B84"
  outline-variant: "#3C4661"
  cockpit-black: "#000000"
  on-cockpit-black: "#FFFFFF"
```

## Typography

Typography prioritizes maximum legibility at both standard sizes and 200% Android font scaling. **Archivo** delivers crisp geometric-grotesque headlines with clear character differentiation. **Reddit Sans** handles all body copy and button labels with open apertures. **Source Code Pro** renders ICAO codes, frequencies, headings, altitudes, and airspeeds with `tabular-nums`.

```yaml
typography:
  display-lg:
    fontFamily: "Archivo"
    fontSize: 44px
    fontWeight: 700
    lineHeight: 50px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Archivo"
    fontSize: 32px
    fontWeight: 700
    lineHeight: 38px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Archivo"
    fontSize: 34px
    fontWeight: 700
    lineHeight: 42px
    letterSpacing: -0.25px
  headline-lg-mobile:
    fontFamily: "Archivo"
    fontSize: 26px
    fontWeight: 700
    lineHeight: 32px
    letterSpacing: 0px
  headline-md:
    fontFamily: "Archivo"
    fontSize: 22px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: 0px
  title-lg:
    fontFamily: "Reddit Sans"
    fontSize: 18px
    fontWeight: 600
    lineHeight: 24px
    letterSpacing: 0px
  body-lg:
    fontFamily: "Reddit Sans"
    fontSize: 16px
    fontWeight: 400
    lineHeight: 24px
    letterSpacing: 0px
  body-md:
    fontFamily: "Reddit Sans"
    fontSize: 15px
    fontWeight: 400
    lineHeight: 22px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Reddit Sans"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: 0.1px
  label-md:
    fontFamily: "Reddit Sans"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0.1px
  mono-lg:
    fontFamily: "Source Code Pro"
    fontSize: 28px
    fontWeight: 700
    lineHeight: 34px
    letterSpacing: 0px
  mono-md:
    fontFamily: "Source Code Pro"
    fontSize: 15px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0px
```

## Layout & Spacing

Every screen uses a single-column vertical fluid layout on mobile (`390px` base) with generous `16px` horizontal page padding and `12px`–`16px` vertical gaps between list items. Containers grow vertically (`min-h-[48px]` or `min-h-[56px]`, never fixed heights) so text wraps cleanly at 200% font scaling without clipping or overlapping.

- **Reading Order:** Top `<header>` with one clear `<h1>` screen title -> `<main>` with one vertical list of grouped sections/controls -> bottom `<footer>` with a full-width Back button (`min-h-[52px]`, skipped only on the root Home screen).
- **Touch Targets:** Every interactive button, toggle, radio row, and link enforces at least `48px` (`48dp`) height and `48px` width, with visible text labels on every button (zero icon-only buttons).
- **RTL Support:** Urdu variants set `dir="rtl"` and `lang="ur"` on `<html>`, flipping horizontal flex alignment, borders, and directional arrows automatically.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 24px
  section: 32px
  page-margin: 16px
```

## Elevation & Depth

Hierarchy is established through tonal surface steps (`#0B1220` background -> `#16213A` surface -> `#25304A` surface-container) paired with crisp `1px` or `2px` `outline` borders (`#535E7A`) rather than drop shadows or blur effects. Active focus states use a high-contrast `2px` `#FFC857` ring so low-vision users can track keyboard and TalkBack focus effortlessly.

## Shapes

Corners are generous and tactile—rounded enough to feel approachable in Material 3, yet structured enough to separate adjacent touch targets clearly.

```yaml
rounded:
  sm: 8px
  DEFAULT: 12px
  md: 16px
  lg: 20px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Motion is minimal, instant, and respects `prefers-reduced-motion`. Interactive button presses and toggle states respond within `100ms` using color and opacity only—never layout-shifting animations that could disorient low-vision players or screen-reader focus.

```yaml
motion:
  state-change:
    duration: 100ms
    delay: 0ms
    timingFunction: ease-out
  panel-enter:
    duration: 180ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
```

## Voice & Content Strategy

- **Tone:** Direct, calm, and aviation-authentic. Short sentences that work equally well read visually or spoken aloud by TalkBack and app TTS.
- **Capitalisation:** Sentence case for headings, buttons, and status messages; uppercase for ICAO codes (`OPKC`, `OPLA`) and aviation abbreviations (`METAR`, `TAF`, `QNH`).
- **Action Labels:** Verb-led and explicit (`Run TalkBack Check`, `Begin Flight`, `Use Buttons Instead`). Never use icon-only controls or vague labels like `OK`.
- **Accessibility & Compliance:** Every control carries `aria-label` or visible text and explicit `role` semantics. Weather cards always display report age and simulated fallback status. Virtual economy screens clearly state "Virtual currency only — no real-world value."

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Input Field** → `@components/input-field.html` — `input-field-text`, `input-field-icon`
- **List** → `@components/list.html` — `list-single`, `list-two-line`, `list-leading-icon`, `list-trailing-action`, `list-interactive`, `list-interactive-2`
- **Toggle** → `@components/toggle.html` — `toggle-standard`, `toggle-label`, `toggle-description`
