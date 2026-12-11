# Translating Umweg

Strings live in `strings.xml` files, one set per module (`app/`, `core/*/`, `feature/*/`,
under `src/main/res/`). `values/` is English and the fallback for every unknown locale.
German is in `values-de/`; Austrian-only wording would go in `values-de-rAT/`.

## Adding a language

1. In every module that has `src/main/res/values/strings.xml`, copy it to
   `values-<lang>/strings.xml` (for example `values-fr/`) and translate it. Skip entries
   marked `translatable="false"`.
2. In `core/design/src/main/res/values-<lang>/strings.xml`, set
   - `ui_script` to the ISO 15924 code of the language's script (`Latn`, `Cyrl`, `Grek`,
     `Arab`, …). It picks the font for all of the app's text.
   - `ui_language` to the language's ISO 639 code (`fr`, `it`, …). Search results, walking
     directions and map labels are asked for in this language; services that do not have it
     fall back to local names or English.
   - Both are plain codes, without region or spaces: a value that is not one (the pseudo-locales
     of debug builds garble these strings too) counts as `en` and `Latn`.
3. Run `./gradlew testDebugUnitTest lintDebug`:
   - `FontCoverageTest` lists every character the hand font does not have. The hand font
     covers the Latin-1 letters, Latin Extended-A except ĸ ŉ Ŋ ŋ ſ, Ș ș Ț ț, and common
     punctuation with typographic quotes, dashes and the ellipsis `…`; not the other Latin-1
     signs (`¢ £ ® ±` …) or other scripts (`docs/ASSETS.md` has the full list). Rephrase, or
     ask the font owner to extend the font.
   - For a script other than Latin, the test asks for an override font: add it to
     `HandFont.overrides` and name it in `docs/ASSETS.md`.
   - Lint fails on missing translations and on counts without `plurals`.
4. The language appears by itself in Android's per-app language settings, where the build
   generates the locale list from the `values-*` folders, and in the app's own language
   setting, which lists every `core/design` folder that sets `ui_language`. `UiLanguagesTest`
   checks that each listed language is the one its folder says it is.
5. For a right-to-left language, check the `locale = "ar"` previews of each screen. Each
   paragraph runs in the direction of its first letter that has one (digits and signs have
   none), so a string that starts with a Latin word, or with a placeholder a Latin name can
   fill, would run left to right: start it with a right-to-left mark, `\u200F`. The other way
   round, a left-to-right string that starts with a text placeholder (`%1$s`), which
   right-to-left text can fill, such as a street name, would run right to left, in the app as
   in its notifications: start it with a left-to-right mark, `\u200E`. `LeftToRightMarkTest`
   checks this in every language. The app also isolates the times and distances it fills into
   the walk's notification (`\u2068` … `\u2069`), so each stays whole and reads as it does on
   its own, whatever its script.
6. The pseudo-locale previews (`en-rXA`, `ar-rXB`) show where longer or mirrored text breaks
   a layout. Debug builds carry both pseudo locales; with the developer options on, a device
   lists them among its languages as English (XA) and Arabic (XB).

## Style

- Short, warm, slightly playful. Titles are lowercase in the hand font.
- No exclamation marks.
- An ellipsis is one character, `…`, not three dots (Lint warns about `...`).
- Use `plurals` for every count and positional arguments (`%1$s`) so the order can change.
- Never build sentences from pieces in code; numbers, distances and times are formatted by
  the app per locale.
