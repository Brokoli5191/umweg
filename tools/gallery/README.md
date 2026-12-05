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
| `plan` | empty, typing with results, searching, no results, search failed, locating, planning, direct walk, detour 0 to +80 % with stops, many stops, re-planning, every failure and note, the start field open and typed, the stop sheet with and without picture or text |
| `walk` | walking (banner, rail, bottom bar), direct, passing card (with and without picture or name), places off the route, waiting for a position, re-routing, detours walked, arrived, the stop sheet |
| `starter` | the walk starter's dialogs: notifications question, precise location needed, location off, no Play services |
| `settings`, `cities`, `attribution`, `licenses`, `license` | the settings (theme, language, icon, categories in their states), the cities, data and attribution, the open-source licenses and one license page of each kind |

Each state is drawn in English and German, light and dark, at font scale 1.0 and 2.0, on a
typical phone (411 x 891 dp, `phone`) and a small one (360 x 640 dp, `small`), at density 2.0:

    <screen>-<state>-<lang>-<theme>-<scale>-<size>.png

Pages that scroll are also drawn on a window 4500 dp tall (`phonetall`, `smalltall`), so that
the whole page can be seen.

How it works:

1. `GalleryStates` builds the states from the screens' public state types, with made-up
   places: long German names, a long place text, a picture (a placeholder: the sheet's picture
   frame, as in the previews), many stops. No city or data of the app's own.
2. `GalleryRenderer` sets the language, theme, font scale and window size, draws the screen in
   an activity with a phone's empty status and gesture bars, and saves the pixels. Dialogs and
   sheets are windows of their own; they are drawn over the screen.
3. MapLibre Native does not run on the JVM: the map (`LocalMapStandIn`) is a plain grid. The
   walk, its stops and the position are not drawn on it; they are in the hero image's job.
4. The walk starter's dialogs are the real ones: the test starts a walk through
   `rememberWalkStarter` with a phone that is not ready, or that answers the permission
   question with no.

Look for text that is cut off at font scale 2.0, elements that overlap on the small phone, and
text that is still English in the German files. The test does not judge; it only draws.
