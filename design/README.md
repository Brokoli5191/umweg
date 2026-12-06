# design/

Delivered artwork for Umweg. The app build consumes `glyphs/`, `app-icon/` and `font/hand_regular.ttf`.

| Folder | Content |
|---|---|
| `glyphs/` | 34 fill-only, single-color SVGs (names per `docs/ASSETS.md`). Input for the `importGlyphs` Gradle task. |
| `glyphs-src/` | Editable stroke versions of the same glyphs (round caps/joins). Edit these, then regenerate `glyphs/`. |
| `app-icon/` | Hand-drawn launcher icon: `foreground.svg` (pen blue), `monochrome.svg` (themed icon), `background.txt`. |
| `font/hand_regular.ttf` | "Umweg Hand" 1.100 — the owner's handwriting. 315 glyphs for 310 code points: printable ASCII except `{ }`, the Latin-1 letters and ¡ § ¨ © « ° ´ · » ¿ ×, Latin Extended-A except ĸ ŉ Ŋ ŋ ſ, Ș ș Ț ț, ȷ, ẞ, ‐ ‑ – — − ‘ ’ ‚ “ ” „ … €. Digits proportional; tabular with the OpenType feature `tnum`. Kerning (GPOS `kern`) for letters and the punctuation next to them, computed from the outlines; digits not kerned. Specimens next to it. |
| `font/source/` | The two scans, the owner's photo `scan3.jpg` (symbols and accent marks), the 0.100 font `hand_v0.100.ttf`, and intermediate files. |
| `preview/` | Review sheets (glyphs light/dark, app icon). |
| `tools/` | Offline Python scripts that produced the above (need numpy, opencv-python, fontTools, rsvg-convert; the font also skia-pathops and Pillow with libraqm). **Not part of the app build or CI.** |

Regenerate glyphs: `cd tools/glyphs && python3 outline_svg.py ../..` (writes `glyphs/`, `glyphs-src/`, `app-icon/`).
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
