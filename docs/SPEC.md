# Build prompt: "Umweg", a walking app that takes you the long way

> Paste this whole file as the first message of a Claude Code cloud session on the `umweg` repo.
> The repo already contains `design/` (final artwork and font), `scripts/cloud-env.sh` and `.claude/settings.json`.
> To rename the app, change `APP_NAME` / `PACKAGE` below and nothing else.

```
APP_NAME     = Umweg
PACKAGE      = app.brokoli5191.umweg
FIRST_CITY   = wien          # first city pack; more cities are added as packs (section 4)
LANGUAGES    = de (default), en   # more are added as resource folders (section 8)
```

---

## 0. First actions (before writing app code)

1. Save this prompt verbatim as `docs/SPEC.md`.
2. Create `CLAUDE.md` containing the "Working rules" from section 10.
3. Check the toolchain: `java -version`, `echo $ANDROID_HOME`, `ls /opt/android-sdk`, `/opt/android-sdk/cmdline-tools/latest/bin/sdkmanager --list_installed`. The SDK should already be at `/opt/android-sdk`. If it is not, stop and report. Do not install your own SDK somewhere else.
   Then run `bash scripts/cloud-env.sh` once and check that `~/.gradle/gradle.properties` contains the `cloud-proxy` block (the JVM ignores `https_proxy`; this hands the proxy to Gradle). If `.claude/settings.json` or `scripts/cloud-env.sh` is missing from the repo, stop and report.
4. Read `design/README.md` and look at `design/preview/*.png` and `design/font/specimen_light.png`, so you know the delivered artwork.
5. Look up the **current stable** versions on Maven Central / Google Maven before adding a dependency: AGP, Kotlin, Compose BOM, MapLibre Android SDK (`org.maplibre.gl:android-sdk`), OkHttp, kotlinx.serialization, Room, DataStore, Material Icons/Symbols. Write the versions to `gradle/libs.versions.toml` and note in the commit message where each one came from. Do not take versions from memory.
6. Make sure `./gradlew assembleDebug testDebugUnitTest` runs green on an empty scaffold before you start the milestones.

## 1. Product

A pedestrian directions app that deliberately takes a detour. The user enters a destination and chooses how much longer they are willing to walk. The app then finds a walking route that passes things worth seeing: public art, tree-lined streets, old buildings, fountains, memorials, small oddities. A hand-drawn, ink-on-paper look carries the identity. The app works everywhere through global open data, and works better in cities that have a city pack.

This is an **original app inspired by a concept**. Do not copy names, copy text, icons, illustrations or lettering from any existing app.

### Core flows

**A. Plan**
- Show a full-screen map with the app wordmark (handwritten) and a "+" button top-left/right, and an underlined search field (a single ink line, no box).
- Search autocomplete (see section 4) returns the destination. The start is the current location, or a second field if the user taps the "from" link.
- Bottom area:
  - a **detour control**: a horizontal slider whose track is a hand-drawn ink line. It is almost straight at 0 and wobbles and curls more as the value grows. It has a label at each end. Values are 0 %, +15 %, +30 %, +50 %, +80 % of the baseline walking time, with snap points.
  - a summary line: distance · duration · extra minutes, formatted per locale.
  - a primary "start" button in an ink-outline pill.
- The map shows the wander route as a thick pen-blue line, the direct route as a thin dashed grey line, every stop on the route as its category glyph, and the stumbling stones within 15 m of the route as theirs (never stops; a tap opens their sheet).
- Moving the slider re-plans with a debounce of about 400 ms. While a walk is planned again (also after a category switch, or a retry once the direct route is known), the summary keeps the last numbers, faded (after a failure it shows that the walk is being planned), and the map shows only the direct route, dashed: the last route and its glyphs leave at once, and the new route is drawn in when it comes.

**B. Stop detail (bottom sheet)**
- Category glyph, a handwritten title, and a category label.
- An image (Wikipedia/Wikimedia Commons or the city source, when one exists) with rounded corners.
- An extract of 2–4 sentences, in the app language when available.
- A source line ("from Wikipedia", the city's dataset name, "OpenStreetMap"), linked, with the license (CC BY-SA, CC BY 4.0, ODbL) in the attribution.
- Open it by tapping a glyph on the map or a stop in the list.

**C. Navigate**
- Top banner (ink surface): maneuver arrow, distance, instruction.
- Left edge: a thin vertical progress rail with the stops drawn as small glyphs and a dot for the current position.
- The **"you're passing"** card appears when the user comes within about 40 m of a stop, where the window has room for a whole touch target with one line of its title (its thumbnail shrinks to fit) and, beside the map buttons, for that line to show at least the title's first letters. Where the window lacks that room, the bottom bar leaves out its distance left for the card, and then its arrival time, as far as that brings the card; where it would not, the bar keeps them. It shows a thumbnail, the title and the category, and tapping it opens the detail sheet. It is also posted as a notification while the app is in the background.
- Bottom bar: arrival time, minutes left, extra minutes (counts down as detours are completed), distance left, and an end button (circled ×).
- Stumbling stones within 15 m of the route are always drawn, unless History is switched off in the settings. Eye toggle: show or hide the other places that are not on the route (never a stone off the route).
- Recenter button.
- Re-route when the user is more than 30 m off route for 10 s. Recompute from the current position and keep the remaining selected stops if they still fit the budget, otherwise drop the worst.

**D. Settings**
- Appearance: Light / Dark / Grey (section 2). There is no "System" option: a new install starts in the look the system has at its first start (Dark on a dark system, otherwise Light) and keeps it until it is changed. An install an older version left on "System" settles the same way, once.
- Language: System default plus every shipped language (per-app language, section 8).
- App icon: Hand-drawn / Material (section 2, "App icon"). Only show this row when both variants exist.
- Categories on/off: art, trees, historic, curiosities, fountains, parks.
- Cities: the list of installed city packs with their sources (read-only for now).
- Data and attribution screen (every source and license, including the active city packs), plus app version and a GitHub link.
- Units: follow the locale (metric for de-AT). Keep imperial support in the formatting layer, but don't add a setting for it.

## 2. Design system

The identity is **ink on paper**: warm off-white paper, near-black ink for text, one fountain-pen blue for everything interactive or "drawn". It should be quiet and generous with whitespace, and use almost no shadows.

### Color tokens

| Token | Light ("paper") | Dark ("night paper") | Grey |
|---|---|---|---|
| paper (background) | `#FBF8EC` | `#14151A` | `#000000` |
| paperRaised (sheets, cards) | `#FFFDF4` | `#1C1D24` | `#000000` |
| ink (primary text, banner bg) | `#17171A` | `#ECE8DA` | `#FFFFFF` |
| inkMuted (secondary text) | `#86837A` | `#9C998F` | `#999999` |
| pen (accent, route, glyphs) | `#2236C4` | `#8FA3FF` | `#FFFFFF` |
| penDim (dashed direct route) | `#9A988F` | `#5A5C66` | `#B0B0B0` |
| rule (hairlines) | `#17171A` @ 85 % | `#ECE8DA` @ 70 % | `#FFFFFF` @ 70 % |

- The code departs from two values of this table for contrast, and `ContrastTest` checks both: inkMuted is `#726F68` in light mode, for 4.5:1 as body text on paper, and penDim is `#939087` light and `#60626D` dark, for the 3:1 that WCAG 2.1 (SC 1.4.11) asks of a line that carries meaning (the dashed direct route, the rest of the walk on the progress rail). penDim moved along its own hue by the smallest step that passes.
- In dark mode the pen blue is lifted, because the light-mode blue fails contrast on dark paper. Verify WCAG AA (4.5:1) for pen-on-paper text in both themes with a unit test that computes contrast ratios, and adjust the hex values if the test fails.
- In dark mode the navigation banner flips to `paperRaised` with an ink-colored outline, not pure white.
- Grey is white on black for AMOLED screens, with the map in greys (section 3). Like dark mode, it has light system bar icons and puts the banner on `paperRaised` with an ink outline. Sheets and cards are as black as the ground, so their hairline is ink at 30 % instead of 15 %. Pictures keep their colors, and errors stay red: `#FF3B3B` (5.9:1 on black), not the dark palette's salmon. `ContrastTest` checks grey like the other two: inkMuted 7.4:1 and penDim 9.7:1 on black, penDim at least 3:1 on every area and line of the grey map, the white route and glyphs at least 7:1 on every one of them, and the map labels at least 4.5:1 on their halo.
- A note that reports a failure (a search or a service that does not answer, no position or only a rough one, no way found, a destination too far for a walk, places that did not load, a walk that cannot start) is written in `error`, red ink in all three palettes (`#A8352B` light, `#F2A497` dark, `#FF3B3B` grey), with no glyph of its own. These are not failures and keep their ink: an empty search result ("Nothing found."), the note that no places are worth a detour, the note that a walk is too long for a detour, being there already, a hint and a confirmation.
- **Disable dynamic color / Material You** for the app UI. The palette is the identity. Use Material 3 (Compose `material3`) only as the component base and override every color, shape and typography token. (The *Material app icon* variant below is a separate thing.)

### Typography
- **All of the app's text** (titles, the wordmark, buttons, body text, numbers, labels and data such as place names and descriptions): the owner's handwriting font **"Umweg Hand"**, delivered as `design/font/hand_regular.ttf`. Copy it into `:core:design` as `res/font/hand_regular.ttf` (a Gradle copy task, so `design/` stays the single source). It covers A–Z, a–z, 0–9, Latin-1 letters incl. ÄÖÜäöüß ẞ, common punctuation and & % + € @ # *. Do not use any other handwriting font.
- **Wordmark:** the app name set in the hand font (lowercase, with a trailing period: "umweg."), not an image.
- Resolve the hand font through **one** `HandFont` provider that supports **per-script overrides**. If the app language uses a script the hand font doesn't cover (Cyrillic, Greek, CJK, Arabic, …), all text uses the configured override for that script, or falls back to the system sans. Write a unit test that checks the hand font's cmap covers every character used in each shipped `strings.xml`, and fails with a list of missing characters.
- **Two exceptions, in the system sans:** the map, whose labels come from the map style (section 3), together with the basemap credits written over it; and the license texts on the open-source licenses page, long legal text to be read through (their headings are in the hand font).
- Data can hold letters the hand font lacks (a place's name in another script, say). Android draws those from its fallback fonts at Material's size for the role, in sp, so that at every font scale they are as large as Material's text: the hand font's size divided by its enlargement, or 13 and 12 sp in the three smallest roles, which the hand font sets a size up. Digits, spaces and punctuation between two such letters, or between one and the paragraph's start or end ("Οδός Ερμού 12"), go with them, and so does the punctuation Android draws in their font right after them; both marks of a pair of brackets or quotation marks take the size of what they enclose, and a pair set at the fallback font's size takes all it encloses with it ("Kelmarin (Οδός Κελμαρίνης 12) Ufer"); a mark the hand font lacks (‹ › { } ⟨ ⟩, full-width and CJK brackets) is the fallback font's, at its size. The text itself stays as it is.
- **Sizes:** Material 3's type scale with every role overridden. The hand font's lowercase letters are small, so it is set larger than Material's sizes, with no tracking and with line spacing of its own. It has a single weight: emphasis comes from size and color, and bold or italic is never synthesized. An override font or the system sans keeps Material's sizes.
- **Numbers:** the hand font's digits are proportional, as running text wants them. The numbers that count in the nav bar, the distance to the next turn and the time left, ask for its tabular forms (the OpenType feature `tnum`, one width for every digit), so they do not jitter. A font standing in for it is asked for tabular figures too. Nothing else relies on digits sharing one width.
- Titles are written in lowercase in the hand font (only for scripts that have case). Body text uses normal capitalization.

### Shapes and lines
- Buttons are hand-drawn outline pills: an irregular stroked path, not a perfect stadium shape. Implement a `HandDrawnOutline` `Shape`/`Modifier` that generates a slightly wobbly closed path from a seed, so it stays stable across recompositions.
- Input fields use a single bottom rule with no box.
- Bottom sheets have a 28 dp top radius, a paperRaised background and a 1 dp ink hairline at 15 % (30 % in grey) instead of a shadow.

### Glyphs (icons): delivered, owner-drawn
All 34 glyphs are **final and already in `design/glyphs/`** (fill-only, single-color SVGs). **Do not redraw, restyle or replace them.** Their hand-drawn line (an oval nib whose width follows the direction of the stroke, soft, tapering or inky ends, bowed runs, rounded corners, circles closed by hand) is part of the delivered look; `design/tools/glyphs/` adds it to the owner's clean stroke sources when they are outlined (`docs/ASSETS.md`).

- Write `docs/ASSETS.md` with the asset list and specs from the "Asset list" appendix at the end of this file, and mark every listed asset as delivered.
- Add a Gradle task `importGlyphs` that converts every SVG in `design/glyphs/` into a VectorDrawable in `:core:design` (`res/drawable/glyph_<name>.xml`). It must fail the build if a required name is missing, an SVG uses strokes instead of fills, or uses more than one color. Changing a glyph must be a pure file drop into `design/glyphs/` plus a rebuild.
- Only if a glyph the UI needs is not in the appendix: create a simple placeholder in the same style, mark it `placeholder` in `docs/ASSETS.md` and mention it in the milestone summary.
- `design/tools/` contains offline Python scripts that produced the artwork. They are not part of the build or CI; don't wire them in.
- All glyphs are tinted at runtime with the `pen` token (or `ink` where noted), so one source works in both themes.
- Show all glyphs on a "glyph sheet" debug screen (debug builds only), in both themes, at 1×, 2× and in map-marker size.
- Maneuver arrows have `autoMirrored="false"` (left stays left in RTL). Back/forward chevrons have `autoMirrored="true"`.

### App icon: two variants
1. **Hand-drawn icon (default):** the owner's spiral, delivered in `design/app-icon/`: `foreground.svg` (108×108, pen blue), `monochrome.svg` (themed icon layer), `background.txt` (paper color). Convert to an adaptive icon with all three layers.
2. **Material icon (alternative):** an adaptive icon built from a Material Symbols glyph (Rounded style, e.g. `route` or `directions_walk`, whichever reads better at 48 dp) on a `pen`-blue background with a paper-colored glyph, plus a **monochrome layer** so Android 13+ themed icons recolor it.

Wire both as `activity-alias` launchers. Exactly one is enabled (hand-drawn by default). The settings row "App icon" switches them via `PackageManager.setComponentEnabledSetting`. Add a short note in settings that the launcher may take a moment to update.

### Motion
- Draw the route line in with an animated `trimPath`-style reveal when a plan arrives: on the plan map each route that comes (also one the same as before), once the camera has come to rest, like a pen from the start to the destination, in 1–2 s by the walk's length, slow at both ends; on the walk map each new route (the first one, and a re-route) in ≈ 900 ms, ease-out. A map made again (the theme changed, the screen came back) shows it at once.
- Glyphs pop in with a slight scale and rotation wobble: on the plan map each one as the pen reaches it, on the walk map staggered.
- The "you're passing" card slides up with a spring.
- Use expressive but sparing motion: no motion on scroll, and respect the system's reduced-motion setting (with animations off, a route and its glyphs are there at once).
- Content that loads (the first search suggestions, the route summary while a plan is drawn, a stop's picture and text, a picture from the web) gets skeletons shaped like it: faint ink on paper, breathing slowly, still with the system's animations off. A skeleton appears only after 150 ms, so a fast load shows none, and screen readers hear the screen's status ("Looking…") instead of the shapes. Finding the position keeps its text, since it can take many seconds.

## 3. Map

- Use **MapLibre Native Android** (current stable `org.maplibre.gl:android-sdk`, OpenGL variant).
- Vector tiles: OpenFreeMap (`https://tiles.openfreemap.org/…`, no key).
- **Own styles** live in `app/src/main/assets/styles/paper.json`, `night.json` and `grey.json`. Derive them from the OpenFreeMap *positron* style and recolor:
  - paper: background `#F3EFE2`, blocks slightly warmer, parks muted green `#CFE3B8`, water `#CFE0EA`, streets white with thin grey casing, labels in an ink grey sans.
  - night: background `#15161B`, blocks `#1B1D23`, streets `#2A2D36`, parks `#1E3025`, water `#17263A`, labels `#8D8A80`.
  - grey: greys only, no area or line lighter than `#575757` (white on it is 7:1 or better, so the route and glyphs stand out), and the areas about 6 L* (CIE lightness) apart: background `#000000`, blocks `#131313`, wood `#1F1F1F`, parks `#2C2C2C`, buildings `#393939`, water `#474747` (the lightest area), streets `#575757`, labels `#B8B8B8` with a black halo.
  - Keep the label density low and drop POI icons from the basemap; our glyphs are the POIs.
  - Map labels use the app language with fallback to the local name (`name:<lang>` → `name`), set at runtime when the language changes.
- Switch styles live when the theme changes, keeping the camera.
- The attribution (`© OpenMapTiles © OpenStreetMap contributors`) shows as text over the first maps of each app start, without interaction, and folds away once they have been on screen for five seconds or at the first touch on a map (pan, zoom, tap), as the OSMF attribution guidelines allow. MapLibre's attribution control ("i"), styled to the theme, stays at all times and lists the sources with their links; the settings' data and attribution page lists every source with its license.
- Render route lines and glyphs as MapLibre layers (GeoJSON sources plus symbol layers with the glyph bitmaps), not as Compose overlays, so they stay smooth while panning.

## 4. Data sources and city packs

Two layers of data:

- **Global sources** run everywhere: OSM via Overpass, Wikipedia, the curated list.
- **City packs** add local open data (tree inventories, public art registers, heritage lists, hand-picked places) for one city. Adding a city must not need changes to the routing, UI or other cities.

Put everything behind interfaces (`PoiSource`, `Router`, `Geocoder`) so sources can be swapped. Set a descriptive `User-Agent` on every request (`Umweg/<version> (github.com/<owner>/<repo>)`). Cache responses in Room with a TTL (POIs 7 days, routes not cached). **Verify each API's current usage policy before integrating it, and summarize the policy in `docs/DATA_SOURCES.md`.** If a policy forbids this use, stop and report it instead of working around it.

### Global sources

| Purpose | Source | Notes |
|---|---|---|
| Walking routes | Valhalla, public FOSSGIS instance (`valhalla1.openstreetmap.de`), `pedestrian` costing with options that favour footways and living streets, for the direct walk too | Multi-location routes via `locations[]` with `type: "through"` for stops. polyline6 decoding. Make the base URL configurable so a self-hosted instance can be used later. Request maneuver texts in the app language (`directions_options.language`), with fallback to English if Valhalla doesn't support it. |
| Autocomplete | Photon (`photon.komoot.io`), biased to the current location, `lang` = app language | Nominatim is only for occasional reverse geocoding; its policy does not allow autocomplete. |
| OSM POIs | Overpass API, one query per corridor bbox | `tourism=artwork`, `historic=*`, `memorial=*`, `heritage=*`, `amenity=fountain`, `natural=tree` + `denotation=natural_monument`, `building` with `start_date` < 1900, `leisure=park` (mapped as an area: with its outline and `opening_hours`). Bounded and with a timeout. Prefer `name:<lang>` over `name`. |
| Notable places | Wikipedia GeoSearch (`list=geosearch`) + REST page summary for extract and thumbnail | Query the wikis in this order, deduplicated by Wikidata QID: app language → the city pack's local languages → English. Attribution: CC BY-SA, plus a link to the article. |
| Hand-picked (global) | `assets/curated/global.json` | Same schema as the city curated files. |

### City packs

A city pack is a folder `app/src/main/assets/cities/<id>/` with:

- `city.json`: `id`, display names per language, `languages` (local languages, used for the Wikipedia order), `area` (GeoJSON polygon; bbox prefilter), `timezone`, `sources[]`, optional `categoryWeights` overrides, `attribution[]`.
- `curated.json`: the hand-picked places for this city (id, names per language, lat/lon, category, texts per language, optional image URL and license).
- optional `README.md` describing the sources and licenses for contributors.

`sources[]` entries are **declarative**: they name a generic adapter type and a field mapping, so most cities need no Kotlin code. Implement these adapters:

- `wfs-geojson` (OGC WFS with a GeoJSON output format and bbox filter),
- `arcgis-featureserver` (ArcGIS REST `query` with an envelope),
- `socrata` (SODA API with `within_box`),
- `geojson-url` / `csv-url` (static file, downloaded once and cached, with a TTL).

The field mapping covers: id, name (per language if available), category (a fixed value or a value map to our categories), lat/lon or geometry, optional description, image, year, species (for trees), and the license string.

If a city needs special logic, it may register a custom `PoiSource` in code under the same id. Treat that as the exception.

Rules:
- The active packs are those whose `area` contains the current position or the route's bbox. A route crossing two cities uses both.
- Outside every pack, the app runs on global sources only, with no degraded UI.
- Validate every `city.json` against a JSON schema (`docs/city.schema.json`) in a unit test, so a broken pack fails CI.
- Write `docs/ADDING_A_CITY.md`: the steps, an example `city.json`, how to find and check a city's open data licenses, and how to test a pack with recorded fixtures.

**First pack: `wien`.**
- Stadt Wien OGD **Baumkataster** (tree inventory) → `wfs-geojson`. The typename and endpoint still need verifying (expected `ogdwien:BAUMKATOGD` on `data.wien.gv.at/daten/geo`).
- Stadt Wien OGD **Kunstwerke im öffentlichen Raum** (public art) → `wfs-geojson`. Same checks as above.
- License CC BY 4.0, attributed as "Datenquelle: Stadt Wien – data.wien.gv.at".
- `curated.json` holds 3 example entries in the 1st district, clearly marked as examples.

**Tree-lined streets (generic):** single trees are not shown as stops. Any source with category `tree` (city tree inventories, or OSM `natural=tree` / `tree_row` as a fallback) feeds the same clustering. Cluster tree points along street segments. A stretch of at least 120 m with ≥ 1 tree per 12 m becomes one synthetic stop of category tree ("avenue", with species from the data if they are homogeneous). Its waypoint is the stretch's midpoint, and the route should pass along it.

## 5. Wander routing (the core; build it with tests)

Let A = start, B = destination.

1. **Baseline:** route A→B with Valhalla pedestrian. This gives length `L0` and time `T0`.
2. **Budget:** `Tmax = T0 × (1 + detour)`. Convert to a distance budget `Dmax` using the baseline's speed.
3. **Corridor:** the candidates are POIs inside the ellipse with foci A and B and major axis `Dmax / 1.25`. The 1.25 factor is a street-network circuity estimate, so it must be a constant to tune (and may be overridden per city pack). Pre-filter by the bbox of the ellipse before querying the sources.
4. **Scoring** per candidate: category weight (global default, overridable per city pack) × richness (has image +, has a text in the app language +, curated ++) × novelty (−, if already visited in the last 30 days and stored locally). Suppress near-duplicates across sources within 25 m (prefer a shared Wikidata QID, then name similarity, never a stumbling stone with a place that is not one) and keep the higher score.
5. **Selection (orienteering heuristic):**
   - Start with an empty stop list.
   - A park with its outline is visited at its deepest point, the point farthest from its edges. One stop is kept for a park, so that short walks lead through green too: of the parks at least 25 m deep whose visit alone adds at most half of `Dmax − L0` by haversine × circuity, the one with the best `depth / (max(addedDistance, floor) + 75 m)` is chosen first, before the greedy insertion, and in step 6 it is dropped last; where no walk with it fits, the stops are chosen once more without it.
   - A park whose `opening_hours` may close it at some minute between now and `Tmax` plus 16 minutes from now (two minutes for each of the 8 stops a walk can have), read on the clocks of the city pack the walk starts in (on the phone's outside a pack), or say anything the app cannot read for sure (public holidays, sunset, …), is no candidate, and neither is a place or a tree-lined stretch on its ground. A park without `opening_hours` is open. A walk, the direct one (step 1) or the one through the stops (step 6), that still runs through such a park is asked for once more around it (Valhalla's `exclude_polygons`); where that finds no walk, the first one stays. Where the walk through the stops is longer than `Tmax` around the park, stops go as in step 6 and the walk is asked for once more, around the park again where it still runs through one; where that does not fit `Tmax` either, the first walk stays.
   - Greedy insertion: for each candidate, compute the cheapest insertion position in the current sequence by haversine × circuity (`addedDistance`); each of the `n` waypoints it adds (a tree-lined stretch has two) adds 75 m more, the way from the street to the place and back. Pick the candidate with the best `score / (max(addedDistance, floor) + 75 m × n)` ratio while the estimated total, those 75 m included, stays ≤ `Dmax`. `floor` is a stop's share of the extra distance, `(Dmax − L0) / 8`, and at least 10 m: within its share a stop's `addedDistance` does not count against it, so in a dense city a bigger detour reaches further out instead of filling up with places right on the way. On equal ratios the place that lies farther to the side of the straight line A→B wins (a place behind A or past B counts as 0), then the smaller id. A place with a score of 0 or less is never a stop.
   - A candidate within 30 m of a stop already chosen is passed there anyway and is not chosen.
   - A stumbling stone (`memorial=stolperstein`), alone or as the bundle of one address, is never a stop, at any detour setting. Other memorials are unaffected. Stones are drawn on the map only where the route passes them, within 15 m of its line (a bundle is drawn at its stone nearest to the route), and never announced.
   - Order the stops by their projection onto the A→B axis to avoid zig-zags and U-turns, then run a 2-opt pass.
   - Cap at 8 stops.
6. **Verify:** request the real route A → stops → B with Valhalla. If it is longer than `Tmax`, scale the detour part of the estimate to the router's detour (never down), drop the stops with the worst score/cost until the scaled estimate fits `Dmax` (one round never drops the last stop that is left, so the router judges at least one), and retry (at most 3 retries, then the direct walk). A route the router cannot find loses its worst stop. If it is much shorter than the budget, try one more insertion.
7. **Detour = 0** returns the baseline route with only the stops that lie within 30 m of it.
8. Output a `WanderPlan`: polyline, maneuvers, stops (with the distance along the route), `T`, `T − T0`, and the baseline polyline (for the dashed line).

Pure Kotlin, no Android dependencies, in its own module `:core:wander`. It knows nothing about cities or languages, only `Poi`, `Router` and weights. Unit tests cover: the ellipse membership, the insertion cost, the ordering/2-opt, the budget loop with a fake `Router`, polyline6 decode, tree-stretch clustering, and dedup.

## 6. Navigation and location

- Use the Fused Location Provider (Play Services location) with high accuracy during navigation and balanced accuracy while planning. When the walk starts at the current position and the balanced fix is missing or too rough to start from, planning asks once for a fresh high-accuracy fix, never a cached one (only with the precise permission, and not after a balanced ask that got no answer in time). With location switched off or without Play services, the start field opens at once.
- During active navigation run a **foreground service** of type `location`, with an ongoing notification that shows the next maneuver and the end button. Request `ACCESS_FINE_LOCATION` before starting it. Do not request background location; the foreground service covers locked-screen use.
- Ask for `POST_NOTIFICATIONS` only when the user starts the first navigation, with a one-line rationale.
- The notification small icon is a dedicated monochrome glyph (`glyph_notification`), not the launcher icon.
- Trigger maneuver announcements at fixed distances (100 m, 30 m). Text only; voice is out of scope for v1, behind a flag.
- Proximity check per stop uses a hysteresis (enter 40 m, exit 70 m) so the card does not flicker.

## 7. Architecture

- Kotlin, Jetpack Compose, Material 3 (themed as above), coroutines/Flow, kotlinx.serialization, OkHttp, Room, DataStore (prefs).
- Modules: `:app`, `:core:wander`, `:core:data` (global sources, adapters, cache), `:core:city` (city pack loading, schema, area matching), `:core:design` (theme, glyphs, hand-drawn shapes, fonts), `:feature:plan`, `:feature:navigate`, `:feature:settings`.
- MVVM with unidirectional state (one immutable `UiState` per screen).
- Manual DI via a small `AppContainer` (no Hilt; the app is small).
- minSdk 28, target/compile the latest stable SDK installed in the environment (check with `sdkmanager --list_installed`).
- Edge-to-edge and predictive back.
- No analytics, no ads, no accounts. Everything else stays on the device.

## 8. Languages (built for more than two)

- **No hardcoded user-visible text** in Kotlin or layouts. Every string lives in `strings.xml`. Make Lint `HardcodedText` and `SetTextI18n` errors, and add a unit test that fails on string literals in `@Composable` `Text(...)` calls in the feature modules.
- Default resources (`values/`) are **English**, so an unknown locale falls back to English. German goes in `values-de/`, because the default must be the most widely understood language, not the owner's. Austrian-specific wording, if any, goes in `values-de-rAT/`.
- Use `plurals` for every count ("1 minute / 5 minutes") and positional format args (`%1$s`) everywhere, so translators can reorder.
- Format numbers, distances, durations and times with locale-aware APIs (`MeasureFormat`/`NumberFormat`, `DateTimeFormatter.ofLocalizedTime`). Don't concatenate strings for units.
- **Per-app language (Android 13+):** enable AGP's `generateLocaleConfig`, add `res/resources.properties` with `unqualifiedResLocale=en`, and use `AppCompatDelegate.setApplicationLocales` for the in-app picker, so older Android versions work too.
- Layouts must be **RTL-safe**: only `start`/`end`, mirrored chevrons, no mirrored maneuver arrows (section 2). Each paragraph of text runs in the direction of its first letter that has one (English stays left to right in an RTL layout, a Hebrew inscription right to left in an LTR one; digits and signs alone follow the layout); the app's texts, names and titles stand at the layout's start edge, data paragraphs (a place's description, license texts) at their own start. Add one `@Preview` per screen with `locale = "ar"` and pseudo-locales enabled for debug (`pseudoLocalesEnabled true`).
- Category labels, source names in the UI, onboarding copy: all strings. Data texts (POI names, extracts) come in the best language the source offers (section 4).
- Write `docs/TRANSLATING.md`: how to add a language (copy `values/strings.xml` to `values-<lang>/`, translate, add the locale to the language list, run the font-coverage test, check the RTL preview if relevant).
- The voice is short, warm and slightly playful, written by you, not borrowed. Starting points for German: "loswandern", "Wohin?", "wie sehr darf's ein Umweg sein?", "du gehst gerade vorbei an", "angekommen. schön war's." No exclamation marks. Never use the strings, slogans or descriptions of any existing app.

## 9. Repo, CI, release

- GitHub Actions:
  - `ci.yml` on push/PR: `assembleDebug`, `testDebugUnitTest`, `lintDebug` (including the font-coverage, city-schema and contrast tests).
  - `release.yml` on tag `v*`: build a signed release APK. The keystore comes from the repository's secrets. Create a GitHub Release with the APK and auto-generated notes. If the secrets are missing, build unsigned and say so in the release notes.
- README in English: a hero screenshot placeholder, badges (CI, latest release, license, min Android version), features, how the detour works (one short paragraph and a diagram), supported cities, data sources and licenses, links to `ADDING_A_CITY.md` and `TRANSLATING.md`, build instructions.
- License: GPL-3.0 for the code. Glyphs and app icon CC BY-SA 4.0 (owner's art; note this in `design/LICENSE`). The font is © the owner; its license file goes to `licenses/` once the owner has chosen one (ask before the first release if it is still missing).
- Conventional Commits, one commit per finished step, push after each milestone.

## 10. Working rules (copy into CLAUDE.md)

- Verify library versions and API details from primary sources before using them. Never guess version numbers.
- No secrets in the repo. Configurable endpoints go in `BuildConfig` fields from `gradle.properties`.
- Every milestone ends with `./gradlew assembleDebug testDebugUnitTest lintDebug` green.
- The emulator is not available in this environment. Use JVM unit tests, Robolectric for ViewModel/Room, and Compose `@Preview`s for every screen in both themes. Instrumented tests can exist but don't have to run here.
- If an external API is unreachable from the sandbox (network allowlist), write the code against recorded JSON fixtures in `src/test/resources`, and say which domain needs to be allowed.
- Never put a city name, a language-specific string, or a city's data URL in Kotlin code. They live in city packs and resources.
- Never redraw, restyle or replace the delivered artwork in `design/` (glyphs, app icon, font). Changes to it come from the owner.
- Do not add features beyond this spec without asking. List ideas in `docs/IDEAS.md` instead.
- At the end of each milestone, post a short summary: what works, what is stubbed, what is next.

## 11. Milestones

1. **Scaffold:** modules, version catalog, theme tokens (light + dark), the hand font from `design/font/` with the `HandFont` provider, i18n setup (en default, de, locale config, Lint rules), CI workflow, empty map screen with the paper/night styles switching on the system theme.
2. **Assets pipeline:** `docs/ASSETS.md`, the `importGlyphs` task with its checks over the delivered `design/glyphs/`, `HandDrawnOutline`, the ink slider, the glyph sheet debug screen, both app icons (hand-drawn default, Material alternative) with monochrome layers and the `activity-alias` setup.
3. **Search and baseline route:** Photon autocomplete, Valhalla A→B, route drawn with the reveal animation, summary line.
4. **Data:** global sources, Room cache, the `:core:city` module with the schema and the four generic adapters, the `wien` pack, the glyph layer on the map, the detail sheet with attribution.
5. **Wander routing:** the `:core:wander` algorithm and tests, slider-driven replanning, dashed baseline.
6. **Navigation:** foreground service, banner, progress rail, bottom bar, the "you're passing" card and notification, re-routing.
7. **Settings and polish:** appearance, language and app icon settings, category toggles, the cities and attribution screens, reduced motion, accessibility (content descriptions, TalkBack order, 48 dp targets), RTL and pseudo-locale previews.
8. **Release:** README, `ADDING_A_CITY.md`, `TRANSLATING.md`, licenses, release workflow, tag `v0.1.0`.

Start with milestone 1. Do not ask for confirmation between milestones unless a decision is irreversible or this spec is contradictory.

---

## Appendix: asset list (copy into `docs/ASSETS.md`; everything below is delivered)

### General spec for hand-drawn glyphs
- SVG, viewBox `0 0 24 24` for UI glyphs and `0 0 32 32` for category and marker glyphs, with about 2 units of padding.
- **One color, filled paths only** (convert pen strokes to outlines). No strokes, no gradients, no embedded bitmaps, no text.
- Black (`#000`) fill; the app recolors it.
- Line weight should look like a medium fountain-pen nib at 24 dp: roughly 1.5–2.6 units along a stroke, thinner along the nib and thicker across it, tapering to under 1 unit at soft starts and lifted ends, or ending inky.
- File names exactly as listed below (`design/glyphs/<name>.svg`).

### Categories (32×32)
`cat_art`, `cat_tree`, `cat_historic`, `cat_curiosity`, `cat_fountain`, `cat_park`, `cat_notable`.

### Map markers (32×32)
`marker_start`, `marker_destination`, `marker_position` (current location, has to read as a direction arrow), `marker_rail_stop` (small dot for the progress rail, 16×16 is fine).

### Maneuvers (24×24)
`turn_straight`, `turn_slight_left`, `turn_left`, `turn_sharp_left`, `turn_slight_right`, `turn_right`, `turn_sharp_right`, `turn_uturn`, `turn_arrive`, `turn_stairs`, `turn_generic` (fallback for anything else).

### UI (24×24)
`ui_plus`, `ui_close`, `ui_search`, `ui_recenter`, `ui_eye`, `ui_eye_off`, `ui_settings`, `ui_back`, `ui_external_link`, `ui_info`, `ui_end` (circled ×).

### System
`glyph_notification` (24×24, a simple silhouette that is still legible as a white status-bar icon at 24 dp).

### Hand-drawn app icon (`design/app-icon/`)
- `foreground.svg`: 108×108 canvas, motif inside the central 66×66 safe zone.
- `background.svg` or a single color in `background.txt`.
- `monochrome.svg`: 108×108, single color, same safe zone, a simplified version of the foreground for themed icons.

### Font
- `design/font/hand_regular.ttf` ("Umweg Hand", owner's handwriting), version 1.100.
- Covers: printable ASCII except `{ }`; the Latin-1 letters (À–ÿ incl. Æ Ø Ç Þ Ð Ñ) and `¡ § ¨ © « ° ´ · » ¿ ×`; Latin Extended-A except ĸ ŉ Ŋ ŋ ſ (so Œ œ Ĳ ĳ Ŀ ŀ are in); Ș ș Ț ț; ȷ ˚ ẞ; `‐ ‑ – — − ‘ ’ ‚ “ ” „ … €`. Digits are proportional; the tabular forms (one advance width) come with the OpenType feature `tnum`. Not covered: `{ }`, the other Latin-1 signs (`¢ £ ¥ ® ± ÷ ²` …), ĸ ŉ Ŋ ŋ ſ, and everything beyond these blocks (Greek, Cyrillic, Vietnamese, …). For each further language, either extend the font or name an override font in `docs/ASSETS.md`. The font-coverage test enforces this.
- Kerning: OpenType `kern` (GPOS, scripts DFLT and latn), computed from the outlines by `design/tools/font/refine.py`, for letter pairs and for punctuation next to letters (`. , : ; ' " ‘ ’ ‚ “ ” „ - – — ( ) ? !`). Class kerning: an accented letter follows its base letter. Values from −150 to +60 units; the ink of a kerned pair stays at least 50 units apart (the build checks every pair), and pairs whose marks or bars already come closer are opened by up to +60. Digits are not kerned, so proportional and tabular figures keep their widths.
- A single weight.
