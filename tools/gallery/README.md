# The screenshot gallery

Every screen and every state a user can meet, as PNGs, for looking at before a release and
after a change to a screen. No emulator, no network: Robolectric draws the app's real Compose
screens with native graphics.

```sh
./gradlew :app:testDebugUnitTest --tests '*GalleryScreenshots*' -Pumweg.gallery=build/gallery
```

Without `-Pumweg.gallery`, the tests are left out of the unit tests. A relative directory is
taken from the repository root.

What it renders, in `app/src/test/kotlin/app/brokoli5191/umweg/gallery`:

| Screen | States |
|---|---|
| `plan` | empty, typing with results (also in a Greek search, with made-up names in several scripts), searching, no results, search failed, locating, planning, direct walk, detour 0 to +80 % with stops, many stops, re-planning, every failure and note, the start field open and typed, the stop sheet with and without picture or text, and with an inscription in two scripts (Hebrew and German) |
| `walk` | walking (banner, rail, bottom bar), direct, passing card (with and without picture or name, and with a name and the next street in scripts the hand font lacks), places off the route, waiting for a position, re-routing, detours walked, arrived, the stop sheet |
| `starter` | the walk starter's dialogs: notifications question, precise location needed, location off, no Play services |
| `settings`, `cities`, `attribution`, `licenses`, `license` | the settings (theme, language, icon, categories in their states), the cities, data and attribution, the open-source licenses and one license page of each kind |

Each state is drawn in English and German, light, dark and grey, at font scale 1.0 and 2.0,
on a typical phone (411 x 891 dp, `phone`) and a small one (360 x 640 dp, `small`), at
density 2.0, and in English right to left (`rtl`, light only): the app on a phone set to a
right-to-left language it has no translation for. Its numbers are English there too, as with
Android's "Force RTL layout direction"; a phone set to Arabic or Hebrew writes them in its own
language.

    <screen>-<state>-<lang>-<theme>-<scale>-<size>.png

The `plan` and `walk` screens are also drawn on the typical phone on its side (891 x 411 dp,
`phoneland`).

Pages that scroll are also drawn on a window 4500 dp tall (`phonetall`, `smalltall`), so that
the whole page can be seen. The longest page, the license with 30 parts, fits it at font scale 2.

While changing a screen, draw only what is needed, with environment variables for the Gradle
call (a full run is some 4,500 pictures):

    UMWEG_GALLERY_ONLY='plan-(detour-2|note-too-long)|walk-.*'   # a regular expression for <screen>-<state>
    UMWEG_GALLERY_QUICK=1                                         # only light, 1.0, on the typical phone, in English
    UMWEG_GALLERY_LANG='de,rtl'                                   # only these languages (en, de, rtl), also with QUICK

How it works:

1. `GalleryStates` builds the states from the screens' public state types, with made-up
   places: long German names, a long place text, a picture (a placeholder: the sheet's picture
   frame, as in the previews), many stops. No city or data of the app's own, except one place: the owner's plaque
   (`stop-sheet-inscription`, OpenStreetMap node 9233234967, its name and inscription as tagged).
2. `GalleryRenderer` sets the language, theme, font scale and window size, gives every window a phone's empty
   status bar (24 dp) and gesture bar (16 dp) as window insets, and runs frames until the picture
   stops changing (1.2 s of them unseen, then until two pictures in a row are the same, at most 1.8 s more). What a screen measures in one frame and
   reads in the next (the height of a panel, the padding of the map's attribution), and what an
   effect opens (a dialog, a sheet that slides in), is then in the picture. It saves the pixels.
   Dialogs and sheets are windows of their own; they are drawn over the screen.
   The bars are not dispatched once: Robolectric dispatches zero insets of its own on a window's
   first traversal, which wiped a single dispatch (every screen was drawn without bars before
   this was fixed). Each window answers every dispatch with the bars a phone gives it: the activity and
   material3's modal bottom sheet (windows that fill the screen under the bars) see both, a
   Compose `Dialog` (fits between the bars) sees none. `GalleryInsetsTest` guards this.
3. MapLibre Native does not run on the JVM: the map (`LocalMapStandIn`) is a plain grid. The
   walk, its stops and the position are not drawn on it; they are in the hero image's job.
4. The walk starter's dialogs are the real ones: the test starts a walk through
   `rememberWalkStarter` with a phone that is not ready, or that answers the permission
   question with no.

All the screens are drawn by one test, `GalleryScreenshots.gallery`, on purpose: Compose keeps
the dispatcher of the first test that composes in a JVM, tied to that test's looper. In a later
test of the same JVM, effects never run and state written during layout is never read again:
dialogs do not open, sheets do not slide in, a panel's height stays 0. A picture with no dialog
where one should be, or with a map attribution under a bar, means this has come back (a second
test that renders, or the renderer changed).

Look for text that is cut off at font scale 2.0, elements that overlap on the small phone, and
text that is still English in the German files. The test does not judge; it only draws.

## Known limits

- The map is a grid. The route, the stops and the position are not drawn on it.
- Text is laid out by Robolectric's native Android text stack, not by a device's. Fonts, hinting
  and the exact wrap points may differ a little from a phone.
- Line breaking. The "probe-line-breaks" pictures render narrow boxes with long words under three
  settings. What it shows:
  - The text stack breaks at word boundaries and after a hyphen.
  - With the simple strategy and no hyphens it also breaks inside a word at any letter
    ("Feuchtwan|ger-Hollitsc|her", "Gedächtnis|platz"). That is the "Stra|ße" effect reviewers saw
    in old renders. It is how the simple strategy works, not a rendering bug.
  - With the paragraph strategy and automatic hyphens (the app's body style) it prefers breaks after
    a hyphen ("open-|source-|lizenzen") and does hyphenate some words ("dreifaltig-|keitssäulen",
    with a real hyphen). So hyphenation does show in the gallery.
  - The exact break points come from the gallery's hyphenation dictionary and may differ on a phone.
  - The heading rows of the probe lie below the 891 dp cut of the phone size and are not checked.
