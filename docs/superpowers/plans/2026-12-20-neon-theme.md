# Themes + Neon RGB — design note and plan

**Asked by Kris (20 Dec 2026):** a theme choice in Settings; first new theme is animated gamer-keyboard lighting
(reference: black keys with glowing rainbow outlines and letters in the same colour). Kris chose **Wave** only,
applied to the **whole keyboard** (keys, strip, emoji panel, voice panel). Reference UI: the live preview shown in
chat on 20 Dec (rainbow flowing right-to-left across the keys).

## Design

- `ThemeMode` gains `NEON` ("Neon RGB"). Settings → Theme lists Follow system · Light · Dark · Neon RGB.
  With Neon RGB chosen, two sliders appear: **Speed** (1–10, default 4) and **Glow** (0–10, default 6).
- `KeyboardColors` gains `lighting: Lighting?` (null for the existing themes, so they draw exactly as before).
  Neon colours: board `#050507`, keys `#0C0C10`, popup `#16161C`.
- One clock per keyboard: a `LightingClock` that advances a phase 0..1 at ≤30 frames a second while the keyboard is
  composed (stops when it closes). Speed 4 = one full rainbow cycle every 7.5 s; period = 30 s / speed.
- Colour of anything lit = `hsv(hue, 0.9, 1)` with `hue = 300·x + 25·row − 360·phase` where `x` is the element's
  centre as a share of the keyboard width. So the rainbow spans the board and flows across it.
- `Modifier.neon(shape, row)`: draws the outline and glow (three stroked shapes, widening and fading — no blur
  filter) and recolours the element's own text/icons to the same hue (offscreen layer + `SrcIn`). The phase is read
  only while drawing, so a frame redraws but never recomposes or re-lays out a key: typing speed is unaffected.
  No-op when `lighting` is null.
- Used on: letter/function keys, strip buttons (gear, ✨ แก้, suggestions' text, mic), emoji top row and tabs/ABC,
  voice panel buttons, fix card outline.

## Tasks
1. `ui/Lighting.kt`: `Lighting`, `neonHue`, `LightingClock` (frame throttle), `LocalLighting`, `Modifier.neon`. Tests:
   hue formula, period from speed, ≤30 fps throttle, no-op without lighting.
2. Prefs: `NEON`, `neonSpeed`, `neonGlow`. Tests: defaults, persist.
3. Keys, strip, emoji, voice, fix card use `Modifier.neon` / `LocalLighting`. Tests: neon keyboard renders and types;
   other themes have no lighting.
4. Settings: Neon RGB chip and the two sliders. Test: choosing it shows the sliders.
5. Version 0.6.0; render dark/neon frames to check; APK; push.
