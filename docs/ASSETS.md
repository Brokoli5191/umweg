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
`core/design/build.gradle.kts`.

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

## Asset list

### General spec for hand-drawn glyphs
- SVG, viewBox `0 0 24 24` for UI glyphs and `0 0 32 32` for category and marker glyphs, with
  about 2 units of padding.
- **One color, filled paths only** (pen strokes converted to outlines). No strokes, no
  gradients, no embedded bitmaps, no text.
- Black (`#000`) fill; the app recolors it.
- Line weight like a fine/medium fountain-pen nib at 24 dp: roughly 1.6–2.2 units, slightly
  irregular.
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
| `design/font/hand_regular.ttf` ("Umweg Hand" 1.100, the owner's handwriting, one weight) | delivered |

- Covers: printable ASCII except `{ }`; the Latin-1 letters (À–ÿ incl. Æ Ø Ç Þ Ð Ñ) and
  `¡ § ¨ © « ° ´ · » ¿ ×`; Latin Extended-A except ĸ ŉ Ŋ ŋ ſ (so Œ œ Ĳ ĳ Ŀ ŀ are in);
  Ș ș Ț ț; ȷ ˚ ẞ; `‐ ‑ – — − ‘ ’ ‚ “ ” „ … €`. Digits are proportional; the tabular forms
  (one advance width) come with the OpenType feature `tnum`.
  Not covered: `{ }`, the other Latin-1 signs (`¢ £ ¥ ® ± ÷ ²` …), ĸ ŉ Ŋ ŋ ſ, and everything
  beyond these blocks (Greek, Cyrillic, Vietnamese, …).
- Kerning (GPOS `kern`, scripts DFLT and latn) for letter pairs and for punctuation next to
  letters (`. , : ; ' " ‘ ’ ‚ “ ” „ - – — ( ) ? !`), computed from the outlines by `refine.py` as
  class kerning (an accented letter follows its base letter): −150 to +60 units, the ink of a
  kerned pair at least 50 units apart. Digits are not kerned.
- Regenerated from the scans and the owner's photo by `design/tools/font/` (see `design/README.md`).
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
