# design/

Delivered artwork for Umweg. The app build consumes `glyphs/`, `app-icon/` and `font/hand_regular.ttf`.

| Folder | Content |
|---|---|
| `glyphs/` | 34 fill-only, single-color SVGs (names per `docs/ASSETS.md`). Input for the `importGlyphs` Gradle task. |
| `glyphs-src/` | Editable stroke versions of the same glyphs (round caps/joins). Edit these, then regenerate `glyphs/`. |
| `app-icon/` | Hand-drawn launcher icon: `foreground.svg` (pen blue), `monochrome.svg` (themed icon), `background.txt`. |
| `font/hand_regular.ttf` | "Umweg Hand" — the owner's handwriting. 162 glyphs: A–Z, a–z, 0–9, Latin-1 letters incl. ÄÖÜäöüß ẞ, punctuation, & % + € @ # *. Specimens next to it. |
| `font/source/` | Scans and intermediate files the font was built from. |
| `preview/` | Review sheets (glyphs light/dark, app icon). |
| `tools/` | Offline Python scripts that produced the above (need numpy, opencv-python, fontTools, rsvg-convert). **Not part of the app build or CI.** |

Regenerate glyphs: `cd tools/glyphs && python3 outline_svg.py ../..` (writes `glyphs/`, `glyphs-src/`, `app-icon/`).
Regenerate the font: copy `font/source/*` next to `tools/font/*.py`, run `extract.py`, `extract2.py`, `build.py`.

Licenses: glyphs and app icon CC BY-SA 4.0 (© Brokoli5191). Font: © Brokoli5191, license to be decided by the owner (SIL OFL 1.1 recommended).
