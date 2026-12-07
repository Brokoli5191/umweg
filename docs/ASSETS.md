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
one source serves every appearance. The drawable name is `glyph_<file name>`, except for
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
   with a fountain pen. All randomness comes from a hash of the glyph's name and of each
   stroke's geometry: a rerun gives identical files, and editing one stroke leaves the others as
   they were.
3. **Outline** (`outline_svg.py`). The ink is traced with OpenCV, each contour smoothed
   (Gaussian, σ 1.5 px) and simplified (0.012 units), specks under 0.03 square units dropped,
   and written as one fill-only `<path>` with nonzero winding, viewBox as before.

**Intensity.** How strongly the hand shows is one number, `INTENSITY` in `pen.py`. At 1.0 the
pass is the first, gentle version (the defaults of `Pen`); `hand_pen()` turns everything up
from there: the wander of ends, corners and runs grows with the intensity, the nib contrast
with its 0.6th power, and the things only a stronger hand does (an oval nib, longer and finer
tapers, inkier blobs, a heavy-to-light trend, bows of at least some size, rounded corners, a loop
that comes in from outside its line) with intensity − 1. The glyphs ship at **2.5**: the
strongest setting that keeps every glyph clean, clear of the edge and legible at 24 dp. Every
glyph lies inside its safe zone but `ui_close`, which is 0.03 units over its nominal one
(padding 5.01, limit 5.04); nothing clips.
From about 2.6 `ui_close` no longer fits its safe zone, and towards 3.2 the lines turn into
scribbles and `ui_end` strays out too.
`outline_svg.py --intensity X` draws one run at another intensity to compare.

What the pen pass does at 2.5 (units are glyph units, 1 unit = 1 dp at 24 dp; widths are
factors of the glyph's stroke width; 1.0 values in brackets where they differ; `Pen` and
`hand_pen` in `pen.py` have every number):

| Part | What it does | At 2.5 [1.0] |
|---|---|---|
| Nib | An oval nib held at a fixed angle [1.0: a round tip whose size follows the direction]: thinner along the nib's long axis, thicker across it, so "/" is heavier than "\\" and verticals heavier than horizontals, as in the owner's X and +. Mean width over all directions = the source's stroke width × 1.04 [× 1], as the tapers take ink. For a 2-unit line: "/" 2.6, vertical 2.4, horizontal 1.8, "\\" 1.6. | nib angle 30° [15°] ± 4° per glyph; thinnest/thickest 0.55 [0.74] |
| Starts | Most strokes start soft (thin, swelling to full width), the rest land with extra ink. | 75 % soft from 0.31–0.41 over 2.6 [0.50–0.66 over 1.6]; else +7–18 % [+3–8 %] |
| Ends | Most strokes lift off (tapering), the rest stop with extra ink. | 60 % lift to 0.31–0.41 over 2.9 [0.50–0.66 over 1.8]; else +7–15 % [+3–7 %] |
| Pressure | Slow swell along a stroke; a trend from heavier to lighter, or back, from one end to the other; more ink where the pen turns a sharp corner. | swell ±12.5 % over 8.75 [±5 % over 14]; trend ±9–18 % at the ends [none]; corner +8 %; never below 0.33 [0.55] |
| Geometry | Each open stroke is drawn run by run between its ends and corners: ends and corners land off, each run bows and wobbles slowly (fading out towards its ends), and the pen turns each corner on a short curve. Circles are uneven. The whole glyph sits on a slow warp field. No high-frequency jitter. | ends ≤ 0.35 [0.14], corners ≤ 0.25 [0.10]; bow 1.8 % of the run plus a normal amount (σ 3.7 %), ≤ 1.0 [σ 1 %, ≤ 0.25]; wobble 0.11 [0.025] over 7; corner curve radius 0.3–0.68, less at acute corners [none]; circles ±0.0085 per unit of perimeter, ≤ 0.58 [0.0022, ≤ 0.14]; warp 0.39 [0.12] over 26 |
| Closing a shape | A circle starts between 11 and 2 o'clock, coming in from a little outside its line; it runs on past its start and peels off inwards as the pen lifts (the visible start and tick of a hand-closed O, as in the hand font). A shape with corners starts at one and overshoots it. | lead-in 0.23–0.45 [none], run-on 1.3–2.2 [0.9–1.5], peel 0.67–1.05 [0.35–0.55] (both less in small rings), lift to 0.45–0.60; overshoot 0.21–0.53 [0.12–0.30] |
| Joints | A stroke that ends on another stroke's line (a T-joint) lifts the pen as it arrives, so its end does not bulge out on the far side, or runs on across the line; never into a loop. Arrow tips and corners keep their own ends. | run-on 0.21–0.70 [0.12–0.40] in 60 % of clear T-joints |
| Knockouts | A white stroke ends the strokes drawn before it with pen ends short of the gap, instead of cutting them; stubs shorter than two widths are left out. | the gap keeps 65 % of the white stroke's margin |
| Fills | Dots come out uneven and out of round; the squares of the checkered flag move with shared corners, so they still meet. | dots ±8.8 % [±4 %], outline wobble 3.75 % [1.5 %] |
| Calm | Where the clean glyph keeps a narrow white channel beside a line (measured across each line and ahead of its free ends; lines that meet, white that widens away from a corner, and knockouts do not count), the hand there moves back towards its 1.0 self, so the channel stays open: the trunks of the trees, the column's flutes and volutes, the lashes of the eye, the dot in the info sign, the inside of the gear's teeth. A glyph can ask for the same at its arrowheads, along a line that crosses it out, and where the pen closes a ring (per-glyph settings below). | 1.0 beside a channel of 0.8 or less, 2.5 beside one of 2.2 or more |
| Fit | If the drawing strays out of the glyph's safe zone (the clean glyph's smallest margin less 0.15), it is drawn again smaller about its centre, or about the map anchor of `marker_destination` (repeated while a blob still reaches out, never below 0.9 in all). | |
| Ink | Ink settles into the sharp inner corners where strokes overlap and fills tiny pockets of white that strokes close off. | closing, radius 0.06; pockets under 0.06 square units |

Per-glyph settings (`OVERRIDES` in `pen.py`, the glyph's pen at 1.0, which `hand_pen` turns up
like the defaults; `share` is the part of the intensity above 1.0 a glyph takes):

- `glyph_notification`: an even silhouette for the white status-bar icon, without thin ends
  (thinnest/thickest 0.86, ends at 0.86–0.92, never below 0.85), and none of the stronger hand
  (share 0): it stays calm and solid at every intensity.
- `cat_historic`, `cat_park`: close parallel lines (the flutes, 0.6 units apart; the small tree's
  trunk, 0.4) get a steadier hand (ends ≤ 0.08 at 1.0, less bow and wobble) and a rounder,
  slightly finer nib (0.85 at 1.0, 0.74 at 2.5; mean width 0.94), so the white between them
  stays open.
- `marker_rail_stop`: a calmer dot for the 16 dp progress rail (share 0.4).
- `marker_destination` is drawn about its map anchor (11, 26.8), which does not move.

After the review in the app, five glyphs that did not read at their real size got their own
settings (the clean sources stay as they were):

- `ui_eye_off` is drawn by the hand of `ui_eye` (`SAME_HAND` in `pen.py`), so it is the same eye,
  crossed out; its slash (the stroke the knockout frees) takes a quarter of the hand
  (`cross_calm` 0.25), so it stays nearly straight and even and leaves the upper lid, the
  pupil and the lashes.
- `ui_recenter`: open heads (`head_calm` 0): each arrowhead and the last arm's length of its
  shaft are drawn as at 1.0, the arms land and stop (blunt ends) and the shaft lifts as it
  reaches the tip, so no ink pools there. The shafts land at their tails instead of starting
  thin, and the nib is rounder (0.85 at 1.0, 0.74 at 2.5). The four arrows keep apart at
  24 dp instead of running together into a four-pointed star.
- `turn_sharp_left`, `turn_sharp_right`: the same open heads, steady for two arm lengths along
  the shaft (`head_reach` 2), which takes in the hook's corner, and the rounder nib: the head
  reads as a direction, not as a knot at the end of the wave.
- `turn_stairs`: the stroke starts thin at the foot, grows heavier towards the top
  (`trend_sign` −1) and ends in a short, pointed lift (to 0.22–0.28 over 1.3) instead of a long
  taper, so the top step is the head of the stairs.

After the review on the map, where the markers are 28 dp, two more:

- `marker_start`: the ring closes calmly (`close_calm` 0). Where the pen starts and closes it,
  it draws as at 1.0 (no lead-in from outside the line; the pressure and nib of 1.0), easing back
  to the full hand over 6 units either side. The end runs on over the start without peeling off
  inwards (`overlap_offset` 0). The tick of a hand-closed O sat right beside the arrow's tip.
- `cat_fountain`: the jets (and the spout) stop at their ends without extra ink instead of
  ending in a blob or a lifted hook. The bowl's lip has no overshoot where its loop starts, no
  extra ink at its other corner, and corners that land off by at most 0.13 [0.05]. Less warp
  (0.24 instead of 0.39) keeps the jets level on either side of the spout, and the nib is
  rounder (0.85 at 1.0, 0.74 at 2.5). Before this, the fountain read as a CJK character (空) on
  the map.

**Calibration.** The numbers were set against the owner's own pen strokes, an X and a + photographed
on squared paper (`design/tools/glyphs/reference/`), and against the hand font
(`design/font/specimen_light.png`): the heavy "/" and light "\\" of the X, the + with a heavier,
slightly bowed vertical, starts and ends thinner or inky, circles closed with an inward tick.
The line weight stays that of the clean glyphs: on average 98 % of their ink (86 % for
`ui_external_link`, up to 110 % for `turn_uturn`).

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
- Line weight like a medium fountain-pen nib at 24 dp: roughly 1.5–2.6 units along a stroke,
  thinner along the nib and thicker across it, tapering to under 1 unit at soft starts and
  lifted ends, or ending inky (see "How the glyphs are drawn").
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
