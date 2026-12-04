# The README screenshot

`docs/images/hero.png` is the plan screen with a real walk: the one `walk.json` describes,
planned by the app's own view model against the live services, on the app's own map style.

```sh
./gradlew :app:testDebugUnitTest --tests '*HeroScreenshot*' -Pumweg.hero=docs/images/hero.png
```

It needs the network, Node and [Playwright](https://playwright.dev) with Chromium
(`npm install -g playwright && npx playwright install chromium`). Without `-Pumweg.hero`, the
test is left out of the unit tests. The services are the ones in `gradle.properties`; where one
of them cannot be reached, another instance can stand in for the run, as in
`-Pumweg.overpassBaseUrl=https://maps.mail.ru/osm/tools/overpass`.

How it works:

1. `HeroScreenshot` (in `app/src/test`) starts at the position in `walk.json`, searches for
   the destination and plans the walk with `PlanViewModel`, the planner and the services the
   app uses.
2. MapLibre Native does not run on the JVM, so `render_map.js` renders the map in headless
   Chromium with MapLibre GL JS, which reads the same style specification: the app's style
   from `app/src/main/assets/styles/`, the glyphs from `design/glyphs/`, and the route, the
   direct walk, the stops and the markers as the layers that `OverlayLayers` adds. The camera
   frames the route the way the app does.
3. Robolectric draws the app's `PlanScreen` over that map (`LocalMapStandIn`) and saves it.

`walk.json`:

| Key | Meaning |
|---|---|
| `start` | the position the walk starts from; the arrow points the way the walk sets off |
| `destination` | what to search for; the first result is the destination |
| `locale` | the language and region of the screen, its units and the place texts, as `en-AT` |
| `detourStop` | the detour control's stop: 0 direct, 1 +15 %, 2 +30 %, 3 +50 %, 4 +80 % |
| `dark` | the night theme instead of paper |

Places and routes change with OpenStreetMap and Wikipedia, so a new run can find a slightly
different walk. A place source that does not answer is left out, as in the app, without
failing the run, so look at the stops before committing a new image.
