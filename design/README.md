# design/

Delivered artwork for Umweg. The app build consumes `glyphs/`, `app-icon/` and `font/hand_regular.ttf`.

| Folder | Content |
|---|---|
| `glyphs/` | 34 fill-only, single-color SVGs (names per `docs/ASSETS.md`), drawn by hand by the pen pass. Input for the `importGlyphs` Gradle task. |
| `glyphs-src/` | Clean, editable stroke versions of the same glyphs (round caps/joins, even width), written from `tools/glyphs/glyph_defs.py`. The hand-drawn look is not in these files: it is added when they are outlined into `glyphs/`. |
| `app-icon/` | Hand-drawn launcher icon: `foreground.svg` (pen blue), `monochrome.svg` (themed icon), `background.txt`. |
| `font/hand_regular.ttf` | "Umweg Hand" 1.100 — the owner's handwriting. 315 glyphs for 310 code points: printable ASCII except `{ }`, the Latin-1 letters and ¡ § ¨ © « ° ´ · » ¿ ×, Latin Extended-A except ĸ ŉ Ŋ ŋ ſ, Ș ș Ț ț, ȷ, ẞ, ‐ ‑ – — − ‘ ’ ‚ “ ” „ … €. Digits proportional; tabular with the OpenType feature `tnum`. Kerning (GPOS `kern`) for letters and the punctuation next to them, computed from the outlines; digits not kerned. Specimens next to it. |
| `font/source/` | The two scans, the owner's photo `scan3.jpg` (symbols and accent marks), the 0.100 font `hand_v0.100.ttf`, and intermediate files. |
| `preview/` | Review sheets (glyphs light/dark, app icon). |
| `tools/` | Offline Python scripts that produced the above (need numpy, opencv-python, fontTools, Pillow, rsvg-convert; the font also skia-pathops and Pillow with libraqm). **Not part of the app build or CI.** `tools/glyphs/reference/` holds the owner's pen strokes the pen pass is calibrated against. |

Regenerate glyphs: `cd tools/glyphs && python3 outline_svg.py ../..` writes `glyphs-src/` from
`glyph_defs.py` (the clean strokes; edit the glyphs there), then draws each glyph by hand with
`pen.py` and outlines it into `glyphs/`. The output is the same on every run (with the same
library versions). How strongly the hand shows is `INTENSITY` in `pen.py` (2.5 as shipped;
1.0 gives the first, gentler pass); `--intensity X` draws one run at another value to compare.
The pen pass, its parameters and per-glyph settings are described in
`docs/ASSETS.md` ("How the glyphs are drawn"). It needs Python 3 with numpy and opencv-python
(tested with Python 3.13, numpy 2.5.3, opencv-python-headless 5.1.0.95). Add `--app-icon` only
to rebuild `app-icon/` (and `glyphs-src/app_icon.svg`) from `glyph_defs.py`; that path renders
with rsvg-convert (tested with 2.58.0) and does not redraw the icon.
Review sheets: `cd tools/glyphs && python3 preview.py ../.. ../../preview` (needs Pillow and
rsvg-convert) writes `glyphs_light.png` and `glyphs_dark.png`; `--app-icon` also writes
`app_icon.png`.
Regenerate the font: `cd tools/font && python3 extract3.py && python3 refine.py && python3 specimen.py`.
`extract3.py` traces the photo `font/source/scan3.jpg` into `font/source/glyphs3.json`; `refine.py` reads that and
`font/source/hand_v0.100.ttf` and writes `font/hand_regular.ttf` (byte for byte the same on every run): letters sized to one
height per kind and one stroke weight, the drawn symbols and marks added, accented letters composed by one rule, proportional
digits with their tabular forms behind the OpenType feature `tnum` (`--photo-digits` builds with the digits from the
photo instead), and the kerning: class kerning for letter pairs and punctuation next to letters, measured on the outlines,
values from -150 to +60, every kerned pair checked in the written font to keep its ink 50 units apart. `specimen.py`
writes the specimens (it needs Pillow with libraqm, which applies the kerning and `tnum`).
`hand_v0.100.ttf` itself came from the two scans: copy `font/source/*` next to `tools/font/*.py`, run `extract.py`,
`extract2.py`, `build.py`.

Licenses: glyphs and app icon CC BY-SA 4.0, font SIL OFL 1.1, all © Brokoli5191; see `LICENSE`.
