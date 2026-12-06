# Assets

All artwork comes from the owner and lives in `design/`. The app never redraws, restyles or
replaces it; the build converts it. Status as of milestone 2: **every listed asset is
delivered**, nothing is a placeholder.

## How the build uses `design/`

| Source | Task | Result |
|---|---|---|
| `design/glyphs/*.svg` | `:core:design:importGlyphs` | `@drawable/glyph_<name>` (VectorDrawable) |
| `design/app-icon/` | `:app:importAppIcon` | `@mipmap/ic_launcher`, `@mipmap/ic_launcher_round` (adaptive icon) |
| `design/font/hand_regular.ttf` | `:core:design:copyHandFont` | `@font/hand_regular` |

The tasks live in `build-logic/` (`DesignAssetsConventionPlugin`, `AppIconConventionPlugin`) and
write to `build/generated/umweg/res/`; nothing generated is checked in. `design/tools/` produced
the artwork offline and is not part of the build or CI.

**Changing a glyph** is a file drop: replace `design/glyphs/<name>.svg` and rebuild. A new glyph
also needs an entry in `core/design/.../glyph/Glyph.kt`; `GlyphCatalogTest` fails until the
two match. If the UI cannot work without it, add the name to `requiredGlyphs` in
`core/design/build.gradle.kts`. The SVGs themselves are made offline from clean stroke
drawings (next section).

`importGlyphs` fails the build, naming the file and the problem, when

- a required name (the list below) is missing,
- an SVG uses strokes instead of filled paths,
- an SVG uses more than one color, or a gradient, pattern, embedded bitmap or text,
- an SVG uses transforms, opacity, clip paths, masks or filters (outline them first),
- a file name is not a valid resource name (`a-z`, `0-9`, `_`).

The drawables are black; the app tints them at runtime with `pen` (or `ink` where noted), so
one source serves both themes. The drawable name is `glyph_<file name>`, except for
`glyph_notification.svg`, which already has the prefix.

**Mirroring in right-to-left layouts:** `ui_back` is `autoMirrored="true"`. All other glyphs,
in particular every maneuver arrow, are not mirrored: left stays left.

**On the map** the markers are drawn at 28 dp in pen with a thin paper rim, so they stay
legible over streets. `marker_destination` stands on the ring at the foot of its pole, at
(11, 26.8) in its 32-unit grid (`OverlayLayers.kt`); a redrawn flag needs that anchor
updated. The other markers are centered.

**Glyph sheet:** debug builds have a second launcher entry, "Umweg glyphs", that shows every
glyph on paper and at night, at its own size (1×), at 2×, at map-marker size (28 dp), in pen and
once in ink.

## How the glyphs are drawn

The owner asked for glyphs that really look drawn by hand, so the line is drawn by a script
rather than by the stroke renderer. Everything below runs offline in `design/tools/glyphs/`
(`design/README.md` has the commands); the build only sees the finished SVGs.

1. **Clean source.** `glyph_defs.py` holds every glyph as clean strokes (round caps and joins,
   one stroke width per glyph, white strokes as knockouts). It is written unchanged to
   `design/glyphs-src/`, the editable version.
2. **Pen pass** (`pen.py`). Each glyph is drawn again at 100 px per unit, the way a hand draws it
   with a fine fountain pen. All randomness comes from a hash of the glyph's name and of each
   stroke's geometry: a rerun gives identical files, and editing one stroke leaves the others as
   they were.
3. **Outline** (`outline_svg.py`). The ink is traced with OpenCV, each contour smoothed
   (Gaussian, σ 1.5 px) and simplified (0.012 units), specks under 0.03 square units dropped,
   and written as one fill-only `<path>` with nonzero winding, viewBox as before.

What the pen pass does, with its defaults (units are glyph units, 1 unit = 1 dp at 24 dp;
widths are factors of the glyph's stroke width; `Pen` in `pen.py` has every number):

| Part | What it does | Defaults |
|---|---|---|
| Nib | A round tip whose width follows the direction of travel: thinner along the nib's long axis, thicker across it. Mean width = the source's stroke width. | nib angle 15° ± 4° per glyph; thinnest/thickest 0.74 |
| Starts | Most strokes start soft (thin, swelling to full width), the rest land with a little extra ink. | 75 % soft from 0.50–0.66 over 1.6; else +3–8 % |
| Ends | Most strokes lift off (tapering), the rest stop with a little extra ink. | 60 % lift to 0.50–0.66 over 1.8; else +3–7 % |
| Pressure | Slow swell along a stroke, more ink where the pen turns a sharp corner. | ±5 % over 14; corner +8 %; never below 0.55 |
| Geometry | Each open stroke is drawn run by run between its ends and corners: ends and corners land a little off, each run bows slightly and wobbles slowly (fading out towards its ends). Circles get slightly uneven. The whole glyph sits on a slow warp field. No high-frequency jitter. | ends ≤ 0.14, corners ≤ 0.10; bow σ 1 % of the run (≤ 0.25); wobble 0.025 over 7; warp 0.12 over 26 |
| Closing a shape | A circle starts between 11 and 2 o'clock, runs on past its start and peels off inwards as the pen lifts (the small tick of a hand-closed O, as in the hand font). A shape with corners starts at one and overshoots it a little. | run-on 0.9–1.5, peel 0.35–0.55 (less in small rings), lift to 0.45–0.60; overshoot 0.12–0.30 |
| Joints | A stroke that ends on another stroke's line (a T-joint) lifts the pen as it arrives, so its end does not bulge out on the far side, or runs on across the line; never into a loop. Arrow tips and corners keep their own ends. | run-on 0.12–0.40 in 60 % of clear T-joints |
| Knockouts | A white stroke ends the strokes drawn before it with pen ends short of the gap, instead of cutting them; stubs shorter than two widths are left out. | the gap keeps 65 % of the white stroke's margin |
| Fills | Dots come out slightly uneven and out of round; the squares of the checkered flag move with shared corners, so they still meet. | dots ±4 %, outline wobble 1.5 % |
| Fit | If the drawing strays out of the glyph's safe zone (the clean glyph's smallest margin less 0.15), it is drawn again slightly smaller about its centre, or about the map anchor of `marker_destination`. | |
| Ink | Ink settles into the sharp inner corners where strokes overlap. | closing, radius 0.06 |

Per-glyph settings (`OVERRIDES` in `pen.py`):

- `glyph_notification`: an even silhouette for the white status-bar icon, without thin ends
  (thinnest/thickest 0.86, ends at 0.86–0.92, never below 0.85).
- `cat_historic`, `cat_park`: close parallel lines (the flutes, 0.6 units apart; the small tree's
  trunk, 0.4) get a steadier hand (ends ≤ 0.08, less bow and wobble) and a rounder, slightly
  finer nib (0.85, mean width 0.94), so the white between them stays open.
- `marker_rail_stop`: a calmer dot for the 16 dp progress rail.
- `marker_destination` is drawn about its map anchor (11, 26.8), which does not move.

**Calibration.** The numbers were set against the owner's own pen strokes, an X and a + photographed
on squared paper (`design/tools/glyphs/reference/`), and against the hand font
(`design/font/specimen_light.png`): straight strokes with a slight lean, horizontals thinner
than verticals, starts and ends a little thinner or a little inky, circles closed with an
inward tick. The line weight stays that of the clean glyphs: on average 98 % of their ink
(88 % for `ui_eye_off`, whose gaps now end in tapers, up to 103 %).

**Check.** `outline_svg.py` prints each glyph's padding and path length, and `CHECK` where the
drawing has a different number of separate parts or white counters than the clean source (a
gap closed up, or a stroke fell apart). Such a glyph needs a per-glyph setting.

## Asset list

### General spec for hand-drawn glyphs
- SVG, viewBox `0 0 24 24` for UI glyphs and `0 0 32 32` for category and marker glyphs, with
  about 2 units of padding.
- **One color, filled paths only** (pen strokes converted to outlines). No strokes, no
  gradients, no embedded bitmaps, no text.
- Black (`#000`) fill; the app recolors it.
- Line weight like a fine/medium fountain-pen nib at 24 dp: roughly 1.6–2.6 units, thinner
  along the nib and thicker across it, with soft, tapering or inky ends (see "How the glyphs are
  drawn").
- File names exactly as listed below (`design/glyphs/<name>.svg`).

### Categories (32×32)

| Glyph | Status |
|---|---|
| `cat_art` | delivered |
| `cat_tree` | delivered |
| `cat_historic` | delivered |
| `cat_curiosity` | delivered |
| `cat_fountain` | delivered |
| `cat_park` | delivered |
| `cat_notable` | delivered |

### Map markers (32×32)

| Glyph | Status |
|---|---|
| `marker_start` | delivered |
| `marker_destination` | delivered |
| `marker_position` (current location, reads as a direction arrow) | delivered |
| `marker_rail_stop` (small dot for the progress rail, 16×16) | delivered |

### Maneuvers (24×24, never mirrored)

| Glyph | Status |
|---|---|
| `turn_straight` | delivered |
| `turn_slight_left` | delivered |
| `turn_left` | delivered |
| `turn_sharp_left` | delivered |
| `turn_slight_right` | delivered |
| `turn_right` | delivered |
| `turn_sharp_right` | delivered |
| `turn_uturn` | delivered |
| `turn_arrive` | delivered |
| `turn_stairs` | delivered |
| `turn_generic` (fallback for anything else) | delivered |

### UI (24×24)

| Glyph | Status |
|---|---|
| `ui_plus` | delivered |
| `ui_close` | delivered |
| `ui_search` | delivered |
| `ui_recenter` | delivered |
| `ui_eye` | delivered |
| `ui_eye_off` | delivered |
| `ui_settings` | delivered |
| `ui_back` (mirrored in RTL) | delivered |
| `ui_external_link` | delivered |
| `ui_info` | delivered |
| `ui_end` (circled ×) | delivered |

### System

| Glyph | Status |
|---|---|
| `glyph_notification` (24×24, legible as a white status-bar icon at 24 dp) | delivered |

### Hand-drawn app icon (`design/app-icon/`)

| File | Spec | Status |
|---|---|---|
| `foreground.svg` | 108×108 canvas, pen blue, motif inside the central 66×66 safe zone | delivered |
| `background.txt` | one color (paper, `#FBF8EC`); a `background.svg` would also work | delivered |
| `monochrome.svg` | 108×108, one color, same safe zone, simplified foreground for themed icons | delivered |

`importAppIcon` checks that each layer is 108×108, one color and filled paths only.

### Font

| File | Status |
|---|---|
| `design/font/hand_regular.ttf` ("Umweg Hand", the owner's handwriting, one weight) | delivered |

- Covers: A–Z, a–z, 0–9, äöüÄÖÜß ẞ, `. , : ; ! ? ¡ ¿ ' " „ “ ” ‚ ‘ ’ ( ) - – — / · & % + € @ # *`,
  and the Latin-1 letters (À–ÿ incl. Æ Ø Ç Þ Ð Ñ). Not covered: œ Œ, `…` and everything
  outside Latin-1.
- `FontCoverageTest` checks every string resource against the font. A language in another
  script needs an override font in `HandFont.overrides`, named here.
- Override fonts: none yet.

## Material icon (alternative launcher icon)

Not owner artwork: the `route` symbol of **Material Symbols Rounded** (default style: weight
400, unfilled, optical size 48), downloaded from Google Fonts
(`fonts.gstatic.com/s/i/short-term/release/materialsymbolsrounded/route/default/48px.svg`).
It reads as a winding path at 48 dp, closer to Umweg than `directions_walk`.

- Files: `app/src/main/res/drawable/ic_launcher_material_foreground.xml` (paper `#FBF8EC`),
  `ic_launcher_material_monochrome.xml` (themed icon layer), background `#2236C4` (pen) in
  `values/ic_launcher_material.xml`, adaptive icon `mipmap-anydpi/ic_launcher_material.xml`.
- The path data is unchanged, scaled to 48 dp and centered on the 108 dp canvas.
- License: Apache License 2.0 (© Google). The notice goes into the app's license screen and
  the release notes.

## Launcher icon switch

Both icons are `activity-alias` launchers of `MainActivity` (`.LauncherHandDrawn`, enabled,
and `.LauncherMaterial`, disabled). `AppIcon.kt` switches them with
`PackageManager.setComponentEnabledSetting`; `AppIconManifestTest` keeps the manifest and the
code in sync.

## Licenses

- Glyphs and the hand-drawn app icon: CC BY-SA 4.0, © Brokoli5191 (`design/README.md`).
- Font: © Brokoli5191, SIL Open Font License 1.1
  ([licenses/UmwegHand-OFL.txt](../licenses/UmwegHand-OFL.txt)).
- Material Symbols: Apache License 2.0, © Google.
