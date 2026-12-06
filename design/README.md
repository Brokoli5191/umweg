# design/

Delivered artwork for Umweg. The app build consumes `glyphs/`, `app-icon/` and `font/hand_regular.ttf`.

| Folder | Content |
|---|---|
| `glyphs/` | 34 fill-only, single-color SVGs (names per `docs/ASSETS.md`), drawn by hand by the pen pass. Input for the `importGlyphs` Gradle task. |
| `glyphs-src/` | Clean, editable stroke versions of the same glyphs (round caps/joins, even width), written from `tools/glyphs/glyph_defs.py`. The hand-drawn look is not in these files: it is added when they are outlined into `glyphs/`. |
| `app-icon/` | Hand-drawn launcher icon: `foreground.svg` (pen blue), `monochrome.svg` (themed icon), `background.txt`. |
| `font/hand_regular.ttf` | "Umweg Hand" — the owner's handwriting. 162 glyphs: A–Z, a–z, 0–9, Latin-1 letters incl. ÄÖÜäöüß ẞ, punctuation, & % + € @ # *. Specimens next to it. |
| `font/source/` | Scans and intermediate files the font was built from. |
| `preview/` | Review sheets (glyphs light/dark, app icon). |
| `tools/` | Offline Python scripts that produced the above (need numpy, opencv-python, fontTools, Pillow, rsvg-convert). **Not part of the app build or CI.** `tools/glyphs/reference/` holds the owner's pen strokes the pen pass is calibrated against. |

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
Regenerate the font: copy `font/source/*` next to `tools/font/*.py`, run `extract.py`, `extract2.py`, `build.py`.

Licenses: glyphs and app icon CC BY-SA 4.0, font SIL OFL 1.1, all © Brokoli5191; see `LICENSE`.
