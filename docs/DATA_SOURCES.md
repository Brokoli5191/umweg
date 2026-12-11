# Data sources

Every external service Umweg talks to, with its usage policy as checked on the date given.
Re-check a policy before relying on a change in behavior, and update this file when it moves.
If a policy forbids how the app uses a service, the integration stops until that is resolved.

All requests carry `User-Agent: Umweg/<version> (https://github.com/Brokoli5191/umweg) okhttp/<version>`
(`core/data/.../net/UserAgent.kt`) and `Referer: https://github.com/Brokoli5191/umweg`
(`RefererInterceptor.kt`); neither says anything about the user. The spec asks for
`Umweg/<version> (github.com/<owner>/<repo>)`; the scheme and the library were added in
milestone 4 because Wikimedia counts an agent as identified only with an e-mail address or a
*full* URL, and its policy asks for the library (see below). All endpoints are configurable in
`gradle.properties` (`umweg.*`) and reach the code through `BuildConfig`, so a self-hosted
instance needs no code change. The API clients (search, routing, places) open at most two
connections per host (`AppContainer`). A host that answers HTTP 429 or 503 with `Retry-After`
gets no request from the app until that time has passed (at most an hour;
`RetryAfterInterceptor`); the caller sees the source as unavailable and uses the cache.

| Service | Used for | Since | License of the data | Policy checked |
|---|---|---|---|---|
| OpenFreeMap | vector tiles, fonts for map labels | milestone 1 | ODbL (OpenStreetMap), OpenMapTiles schema | 2026-12-04 |
| Photon (komoot) | search autocomplete | milestone 3 | ODbL (OpenStreetMap) | 2026-12-04 |
| Valhalla on FOSSGIS | walking routes | milestone 3 | ODbL (OpenStreetMap) | 2026-12-04 |
| Overpass API on FOSSGIS | OSM POIs | milestone 4 | ODbL (OpenStreetMap) | 2026-12-04 |
| Wikipedia / Wikimedia | notable places, extracts, images | milestone 4 | CC BY-SA (text), per-file (images) | 2026-12-04 |
| Stadt Wien OGD | tree inventory, public art (`wien` pack) | milestone 4 | CC BY 4.0 | 2026-12-04 |

## OpenFreeMap

- Terms: <https://openfreemap.org/tos/> (version of 2026-11-24).
- Free, no key, provided as is, no availability guarantee.
- Interactive map use is the intended use. Automated bulk collection is not allowed; offline
  downloads are limited (at most 3,000 tiles / 50 MB, at most 4 parallel requests, unique
  User-Agent). Umweg only loads tiles for the visible map.
- Attribution: `© OpenMapTiles © OpenStreetMap contributors` on the map: a text label over the
  first maps of each app start, folded away after five seconds on screen or at the first touch
  (the OSMF attribution guidelines allow both), and MapLibre's attribution control ("i") at all
  times, which lists the sources from the TileJSON with their links. The text lives in the style
  metadata.
- The styles in `app/src/main/assets/styles/` are derived from OpenFreeMap's *positron*
  style by `tools/map-styles/derive_map_styles.py`.

## Photon (photon.komoot.io)

- Terms: <https://photon.komoot.io/>: free to use for projects, "please be fair"; heavy use is
  throttled; no availability guarantee.
- Umweg waits for a 300 ms pause in typing, needs at least two letters, and cancels a search
  that a newer one replaces. Results are biased to the current position, or to the map's
  center when there is no position and the map is zoomed in far enough.
- `lang` is the app language. The public instance only knows `default`, `de`, `en` and `fr`
  and answers any other value with HTTP 400 (checked 2026-12-04). `PhotonGeocoder` then
  repeats the search with `lang=default` (the local names) and remembers that for the
  language until the app restarts.
- Nominatim is not used for autocomplete; its policy forbids it.

## FOSSGIS: Valhalla (valhalla1.openstreetmap.de) and Overpass (overpass-api.de)

- Terms: <https://www.fossgis.de/arbeitsgruppen/osm-server/nutzungsbedingungen/>.
- Attribution as ODbL and the OSMF guidelines require, plus a link to
  <https://www.openstreetmap.org/fixthemap>.
- A valid User-Agent that identifies the app (a library's agent is not enough); an HTTP
  Referer where technically possible.
- At most 2 parallel downloading connections; routing at most 1 request per second.
  `ValhallaRouter` sends one request at a time, each at least a second after the answer to the
  one before (`Throttle`), so that two requests never reach the server less than a second
  apart, however long either takes on the way.
- Valhalla (3.9.3 on 2026-12-04) writes maneuver texts in the `language` of the request.
  Umweg sends the app language's code (`de`, not `de-AT`, which Valhalla does not know);
  for a language it does not have, Valhalla answers in English, the fallback the spec asks
  for. Routes are not cached.
- Stops go to Valhalla as `via` locations, not `through` as docs/SPEC.md (section 4) has it.
  Both add no leg and no arrival maneuver, but `through` also forbids a U-turn at the stop,
  so a place at the end of a dead end could only be reached by a loop or not at all. Checked
  against <https://valhalla.github.io/valhalla/api/route/api-reference/> on 2026-12-04.
- Every walk asks for two options of the `pedestrian` costing (`PedestrianCosting`):
  `walkway_factor` 0.7 instead of 1, which makes footways cheaper (`highway=footway` that is
  neither a sidewalk nor a crossing; `highway=pedestrian` and `highway=path` have uses of their
  own that the factor does not reach, in `lua/graph.lua` and `src/sif/pedestriancost.cc` of
  3.9.3-abbd278, the version FOSSGIS runs), and `use_living_streets` 1
  instead of 0.6, which multiplies the cost of a living street by 0.8 instead of 0.96. The
  direct walk takes them too, so that the extra minutes of a wander are its stops' alone.
  Valhalla 3.9.3 has nothing for walkers against a road's class: it weighs a way by its use
  (footway, sidewalk, living street, alley, track and so on), its sidewalk tags, lighting and
  slope (`src/sif/pedestriancost.cc`; the options checked against the API reference above on
  2026-12-07). A sidewalk mapped as its own way (`footway=sidewalk`) counts as a sidewalk, not a
  footway, and a higher `sidewalk_factor` (1.2) only moved walks onto the main roads' own edges,
  which are open to walkers too. `use_lit` above 0 makes every way without a `lit` tag cost
  more, most park paths among them. On 15 walks of 1 to 3 km in Vienna (2026-12-07) the two
  options took the share inside parks from 2.9 to 7.9 % and the share on the edges of trunk,
  primary and secondary roads from 17.4 to 7.0 %; the share running alongside such a road,
  within 30 m, went only from 42.8 to 40.1 %. The walks were 0.8 % shorter on average (at most
  5.4 % longer) and took 1.4 % more time (at most 10.7 %). A walk through six stops to
  Schönbrunn went 16 % longer, through the palace gardens. Valhalla answered the short walks
  as fast as before and long or multi-stop ones 0.05 s slower on average (at most 0.12 s).
  As each request waits a second from the answer to the one before, every slower answer adds
  its extra time to the plan.
  Valhalla does not read `opening_hours`, and it obeys `access:conditional` only for a request
  with a `date_time`: asked for 23:30, it still sent a walk 46 % through the Augarten
  (2026-12-07), which its `opening_hours` close at 17:30 from November to February. The planner
  keeps its stops out of a park that may be closed (docs/SPEC.md, section 5), and a walk that
  still runs through one is asked for again around it (next point).
- A walk, the direct one or the one through the stops, that runs more than 10 m through a park
  that may be closed while it is walked is asked for once more with the park's outer ring in
  `exclude_polygons` (`keepingOutOf`). Of the 15 walks above, one grazed a park for 3.5 m, and
  the shortest way through one ran 21 m in it. Valhalla 3.9.3-abbd278 (`src/worker.cc`,
  `src/loki/polygon_search.cc` and the API reference) takes rings of `[lon, lat]` points,
  closes an open ring, and leaves out every way that crosses a ring or lies inside one. The
  FOSSGIS instance allows 100 points over all rings of a request, each ring's closing point
  counted, and 10,000 m of perimeter. More is HTTP 400 with error 176 ("Exceeded maximum number
  of vertices for exclude_polygons: 100") or 167 ("Exceeded maximum circumference for
  exclude_polygons: 10000 meters"), both seen on 2026-12-08. So a ring goes with fewer points:
  a point is left out only where that cuts a corner off the park by at most 10 m, so the ring
  never takes in the pavement beside it (the Augarten's 89 points become 28). The parks the
  walk runs through longest go first, as many as fit 100 points and 9,900 m (Valhalla measures
  on a slightly larger earth). A ring that holds a waypoint is left out. Where the request
  fails or finds no walk, the first walk stays. The direct walk is asked for around the parks
  once for each set of them it runs through, and the answer, a walk or none, is kept for the
  plan: moving the slider asks again only where the detour changes which parks may close while
  the walk takes. Where the router could not be reached, nothing is kept, so the next plan asks
  again, and so does a retry. A walk planned again on the way keeps out of the parks found
  closed for the plan.
  Recorded on 2026-12-08 (`fixtures/valhalla/valhalla_route_augarten*.json`): the direct walk
  from Karmeliterplatz to Wallensteinplatz runs 891 m (44 %) through the Augarten; with its
  ring it runs none there, is 39 m shorter, and Valhalla answered in 0.24 s instead of 0.17 s.
  How often it happens: of the 15 walks above, at 0, 30 and 80 % each, none was asked for again
  at noon; at 18:00 and 23:30 on a Tuesday in December and at 20:45 in June, only the walk
  through the Augarten was. In the replay of the recorded walks (180 plans, straight lines
  between the stops), no plan asked again at noon, and 2 at 18:00 and 23:30 and 1 at 20:45 in
  June asked again for the walk through the stops.
- The FOSSGIS instance takes at most 10 locations a request and answers more with HTTP 400,
  error 150 ("Exceeded max locations: 10", seen on 2026-12-04). So a walk has at most 8
  waypoints between start and destination (`WanderPlanner.MAX_WAYPOINTS`). A tree-lined
  stretch takes two, its ends, so a walk with stretches has fewer than the 8 stops
  docs/SPEC.md allows.
- Two stops 0.4 m apart, plaques on one building, made Valhalla answer HTTP 500, error 499
  ("Unknown: leg_shape_index not set for intermediate location", 2026-12-04); the same
  point twice, or two points 0.5 to 20 m apart elsewhere, did not. So the planner sends a
  waypoint within 10 m of the one before only once (`WanderPlanner.SAME_SPOT_METERS`), and
  `ValhallaRouter` counts error 499 as no route, so that the planner drops a stop instead of
  giving up on the walk.
- A wander plan asks the router again after the direct walk: once for the walk through the
  stops, up to three more times when a stop has to go (and all that once more without the park
  kept for a stop, where no walk with it fits), once more when the walk is much shorter than
  the detour allows, and once more around a park that may be closed (above); where the walk
  around takes longer than the budget, twice more at most, for the walk with fewer stops and
  for that walk around the park. At one request a second, a plan that drops stops takes a few
  seconds; the map shows the direct walk, dashed, meanwhile. In the timing harness, whose
  router walks as the replay's model of Valhalla below does, the request for a walk much
  shorter than the detour allows came in none of 48 scenarios of 1.1.0 and 1.2.0 (2026-12-11);
  with a router that adds nothing for a waypoint, it came in 5 of 1.2.0's 12 in the dense
  center.
- The planner's estimate of the walk through the stops (docs/SPEC.md, section 5) was shorter
  than Valhalla's first walk in each of 34 plans of the replay of the recorded walks (walks of
  1.2 to 2.4 km at +15, +30 and +80 %, asked on 2026-12-08 and 2026-12-10), and that walk was
  over the budget in 33 of them, by 21.7 % on average and by 74.7 % at most. Fitted to them,
  each came to 1.07 times the estimated detour plus, for each waypoint between the ends, 78 m
  on average (20 to 126 m by walk, half of them 56 to 96 m): the way from the street to a
  place off it and back, and the turn there. A ratio alone fits worse (2.30 times the
  estimated detour, 408 m root mean square against 236 m), and the ratio of the walks at
  +30 % (3.04) took those at +80 % for 600 to 1,700 m longer than they were. So the estimate
  counts 75 m for each waypoint (`WanderPlanner.WAYPOINT_METERS`), on top of a stop's share of
  the allowance (docs/SPEC.md, section 5).
- `ParkReplayTest` replays 144 plans at +15 to +80 % with a model of Valhalla built on that
  fit (1.07 times the estimated detour, and for each waypoint one of the 34 walks' 20 to
  126 m): its figures tell how the planner fares under the model, not how often Valhalla
  agrees. Under the model, a plan asked the router 1.45 times on average instead of 2.31 (at
  most 3 instead of 5), its first walk fit in 85 plans instead of 22, and the walks used 85 %
  of their extra distance instead of 81 %, through 4.8 stops 226 m from the straight line on
  average (held against the share, the 75 m drew them to 154 m from it).
- Live, in 20 plans of this planner on the replay's walks (2026-12-10; walks of 1.0 to 6.6 km
  at +15 to +80 %, each direct walk asked as the app asks it), Valhalla's first walk fit the
  budget in 9, where the model has 12 of the same plans fit; the other 11 were over by 4.6 %
  on average and by 11.3 % at most. A plan asked the router 2.0 times on average after the
  direct walk and 4 times at most (the replay's model on the same 20 plans: 1.45 and 2; on all
  144 above, 1.45 and 3), and each final walk kept to the budget.
- On the way, a re-route (after 10 s more than 30 m off the route) asks again the same way:
  the direct walk from the current position, then the walk through the stops still ahead.
  A walker who stays off the route causes at most one re-route per 10 s; when the router
  cannot be reached, the old route stays.
- Service URLs should not be hard-coded in the app (they are configurable, see above).
- Apps must publish an operator contact e-mail address that is easy to find on the app's
  website and store listings. Umweg's is brokoli5191@gmx.de, in the README's "Contributing and contact" section;
  a store listing needs it too.
- Commercial use only if the services are not a substantial part of an online offering; no
  bulk downloads; no availability guarantee, permission revocable.
- Overpass public instance guidance (<https://dev.overpass-api.de/overpass-doc/en/preface/commons.html>):
  roughly 10,000 requests and under 1 GB per day per user; quotas answer with HTTP 429. The
  same page names "an app for more than just OSM mappers relying on the public instances as
  backend" as a case that only an instance of one's own serves sustainably (checked
  2026-12-05). Umweg keeps its load small (the cache, its grid, output limits), but a wide
  release should point `umweg.overpassBaseUrl` at an instance of its own.
- How Umweg asks Overpass (`OverpassPoiSource`, `OverpassTreeSource`): one POST to
  `<umweg.overpassBaseUrl>/api/interpreter` per square or rectangle of the cache grid (see the
  cache below), with a server-side `[timeout:25]` and an output limit (2,000 places, 5,000
  trees). Overpass answers only once the query is done, so the app waits up to 35 s for it.
  Trees are only asked for beyond the areas of the active city packs that have a tree
  inventory: cells wholly inside such an area are not asked for, and the OSM trees that fall
  inside one are dropped.
- Parks come with their ground. The places query has two more outputs: named parks mapped as
  ways (`out tags geom`) and as relations (`out geom`: a multipolygon with its member ways and
  their points), each with the output limit of its own; a park mapped as a point stays one.
  Overpass does not cut that geometry to the box (checked on `maps.mail.ru`, 2026-12-08), so a
  park that reaches into the box comes whole. The app joins member ways into rings (a point is
  in the park if it lies inside an odd number of them), leaves out the points that lie within
  1 m of the outline without them, and keeps `opening_hours`. A park that is also a monument
  (`heritage`, `historic`) comes in the places output too, with its middle; the one with the
  ground stays. In the box of the recorded walks (66 km² of Vienna, 2026-12-08), the 302 named
  parks' ground takes their part of the answer from about 68 KB to 448 KB (as compact JSON;
  10,012 points); simplified and stored as polylines it is 22 KB. The cache keeps the bounds of a park's
  ground and reads the park for every box that ground meets, also where its middle lies
  outside. The cache of 1.1, whose parks have no ground, is dropped once (`PoiDatabase`
  version 3).
- Opening hours (`OpeningHours`): only what can be read for sure is read (`24/7`, months,
  weekdays, times, `off`/`closed`, as <https://wiki.openstreetmap.org/wiki/Key:opening_hours/specification>
  writes them); anything else (public holidays, sunrise and sunset, fallbacks, comments) means
  possibly closed. In that box 23 of the 302 named parks had the tag on 2026-12-08, and 4 of
  those use `PH` or `sunset`, so they are never stops. The hours are read on the clocks of the
  city pack the walk starts in (`timezone`), on the phone's outside a pack.
- Stumbling stones (`memorial=stolperstein`) at one address become one place, never a stop, drawn on the map only within 15 m of the route (a bundle is drawn at its stone nearest to the route). The address comes
  from `object:street` and `object:housenumber`, else `addr:*`, else `memorial:addr:street` and
  `memorial:addr:housenumber`, else `memorial:addr`, the whole address in one value and the most
  common of these tags (on about half of all stones in taginfo, 2026-12-05): "Grindelallee 132"
  gives the same key as the pairs, and so do "Via Roma, 12" and "Via Roma,12" (the comma after
  the street goes), "Hauptstraße 3 - 5" or "3 -5" (a number range with spaces around the dash is
  the same as 3-5), "Hauptstraße 5 a" (the same as 5a) and "Hauptstraße 5, Wien" (a place after
  the number goes). A value with no house number after its street is used whole. A stone more than 50 m from the first
  stone of its address counts as another address, and stones without an address join one within
  10 m, at most 8 to a place. Two stones are never taken for duplicates by their names, since each
  stands for one person, and a stone is never merged with a place that is not one (a plaque on the wall for
  the same person is another object). The place lists the stones' names (`name`); their `wikidata` and
  `wikipedia` tags are not looked up for it, only the picture's license.
- A memorial without a `description` shows its `inscription`, with `|` as a line break and `||`
  as an empty line (<https://wiki.openstreetmap.org/wiki/Key:inscription>). When the same
  memorial comes from another source too, a description there beats the inscription.
  The sheet lets an inscription flow: a mapper writes a plaque's rows as lines, which on a phone
  would wrap and break mid-sentence, so a line break (a newline or `|`) is shown as a space,
  except after a line that ends a sentence (`.` `!` `?` `…`, a closing quote or bracket after it;
  not after a capital of one or two letters with a stop, "Dr."), between lines of different
  writing direction (the last strong letter of the line before against the first of the next),
  after a line with no letter in it (a date) when the next begins with a capital, and at a
  paragraph break (`||` or an empty line). A row that ends in a letter and a hyphen is a split
  word: joined without a space, the hyphen dropped before a lowercase letter ("Sammel-"
  "wohnungen") and kept before a capital ("Hans-" "Peter"). This is done when the sheet shows the
  text (`flowInscription`), not when the tag is read, so places already in the cache, which keep
  the tag's breaks, show it too. The rules were chosen against 673 inscriptions of one city with
  389 breaks labelled by hand: 75 of 290 scored breaks are wrong (every break kept, as in 1.1.0: 174).
  Name lists, verse and signatures, which a plaque sets one per row, still flow into one line:
  nothing in the text tells them from a sentence. Nor does it tell a suspended hyphen from a split
  word: "Haupt-" "und Nebengebäude" becomes "Hauptund Nebengebäude" (it fires 0 times in the 673;
  a fix would need a word list of the language).
- The cache (`PoiRepository`) works on a grid of 0.01° cells, asked for in squares of at most
  6 × 6 cells. A corridor asks only for the squares in which it lacks cells, each whole, the
  cells it has included, unless the cells it lacks make one rectangle, or the cache already
  holds as many places and trees of the source in the square as the largest answer of it that
  came back cut off since the app started: then only the cells it lacks are asked for, one
  rectangle for each run of them along a row (merged with the same run in the rows below). So
  an area whose answers are never cut off asks as many requests as with whole squares. POIs are
  kept 7 days, and stale ones still serve when the source is unreachable. A source's requests
  go out two at a time; once a request fails, no other request of that load
  starts, whichever thread it waits on, and the one still running is cancelled. An answer that
  reaches the output limit is asked for again in quarters, down to single cells, so a dense
  center is not cut off on one side. A city source whose answer says how many features match
  (WFS `numberMatched`, GeoServer `totalFeatures`) is asked straight away in as many parts as
  that count needs. A source is not asked again for 3 minutes after one of its requests failed
  after 10 s or more (a timeout; each request is timed on its own, from when the HTTP client
  lets it go, not the whole load nor a wait behind other requests to the same server) or was
  answered with HTTP 429, 503 or 504 (the server is busy), however fast; the cache answers
  meanwhile. Any other failure that comes at once (no network for a moment) starts no back-off,
  so the next load asks again. "Try again" on the plan screen ends a back-off at once.
- `overpass-api.de` is not reachable from the build sandbox. The fixtures in
  `core/data/src/test/resources/fixtures/overpass/` are the app's own queries, recorded on
  2026-12-04 (the parks of `overpass_places_parks_volksgarten.json` on 2026-12-08, and those
  around the recorded walks in `core/wander/src/test/resources/live/parks.json`) from another
  public instance running the same software (`maps.mail.ru`, Overpass 0.7.62.4). The app never calls that instance. **Domain to allow for live checks:
  `overpass-api.de`.**

## Wikipedia / Wikimedia

- User-Agent policy: <https://foundation.wikimedia.org/wiki/Policy:Wikimedia_Foundation_User-Agent_Policy>
  (`<client>/<version> (<contact URL or e-mail>) <library>/<version>`).
- API usage guidelines: <https://foundation.wikimedia.org/wiki/Policy:Wikimedia_Foundation_API_Usage_Guidelines>:
  follow the User-Agent policy, honor rate limiting, no concurrent load that degrades the
  service, no spreading requests over several agents, respect the content licenses when
  showing or caching content.
- Rate limits (<https://www.mediawiki.org/wiki/Wikimedia_APIs/Rate_limits>, new in 2026 and
  marked as subject to change; read again 2026-12-08): 10 requests per minute for clients
  without identification, 200 per minute for a client that does not log in but sends a
  compliant User-Agent, counted per minute. The page advises at most 3 concurrent requests and
  honoring `Retry-After` on 429. Umweg's agent is compliant (see the top of this file). The
  robot policy is stricter for the action API.
- Robot policy (<https://wikitech.wikimedia.org/wiki/Robot_policy>, read 2026-12-08), action
  API rules: "If unauthenticated, keep the concurrency of your requests to 1 at a time, and
  below 5 requests per second overall", and "if your request takes more than 1 second to
  serve, please wait 5 seconds before making another request". The limits are "not
  per-domain but global for all Wikimedia properties". (Three at a time is its limit for the
  REST API, which Umweg does not use.) Umweg does not log in, so every action API request it
  makes, the place search's, the detail sheet's and the Wikidata and Commons lookups, waits
  for one shared `WikimediaPacer`: one request at a time, at least 300 ms from the start of
  one to the start of the next (so below five a second and at most 200 a minute), and 5 s
  without a request after one whose answer took more than a second from the request to its
  headers (or that failed after more than a second).
- The same robot policy's media rules (its example is `upload.wikimedia.org`): "Always keep a
  total concurrency of at most 2, and limit your total download speed to 25 Mbps (as measured
  over 10 second intervals)", "Only use originals or one of our standard thumbnail sizes" and
  "Prefer thumbnails to downloading of originals if possible". The standard widths are 20, 40,
  60, 120, 250, 330, 500, 960, 1280, 1920 and 3840 px, and a direct request for another width
  is rejected (<https://www.mediawiki.org/wiki/Common_thumbnail_sizes>, read 2026-12-10).
  Umweg asks for a stop's picture 960 px wide: the `thumburl` that `imageinfo` gives for
  `iiurlwidth=960` (on `thumb.wikimedia.org` in the recorded answers), or where there is none,
  `Special:FilePath` with `width=960`. Coil loads the pictures through its own copy of the
  app's HTTP client, which runs at most two requests at a time in all, whatever their host. A
  stop shows one picture, so the download speed stays far below the limit without a cap of its
  own.
- Extracts are CC BY-SA: the detail sheet names Wikipedia, links the article and states the
  license. Images keep the license of their Commons file, which the sheet states with the
  author and a link to the file page; a picture whose license is not known yet is not shown.

How Umweg uses the APIs (all action API, `umweg.wikipediaApiUrl` with `%s` for the language,
`umweg.wikidataApiUrl`, `umweg.commonsApiUrl`):

- **Places** (`WikipediaPoiSource`): `generator=geosearch` over the corridor's box (shrunk
  around its middle to the API's 10 km limit), `ggslimit=500` (the standard maximum; the recorded answer
  takes it without a warning and resolves `colimit=max` to 500), with `prop=coordinates|pageprops`, `coprop=type|dim` and
  `ppprop=wikibase_item|page_image_free` in the same request. `page_image_free` names the
  article's free lead image; `prop=pageimages` was dropped because it caps at 50 pages and may
  name non-free files (logos on the English Wikipedia). The wikis are asked one after the
  other in the order app language → the active packs' languages → English, and an article
  whose Wikidata item an earlier wiki returned is skipped.
- Not every geotagged article is a place. Articles whose coordinate is typed as an area or an
  event (`city`, `adm1st`, `country`, `river`, `event`, …) or covers more than 2 km (`dim`)
  are dropped, and so are articles that sit within 2 m of such a coordinate (topics placed on
  the city's coordinate). An article whose coordinate carries no type in any wiki is kept only
  to enrich a place another source confirms within 25 m (same Wikidata item or similar name).
- **Detail sheet** (`WikipediaDetails`), one request when a sheet opens and cached with the
  place: `prop=extracts|imageinfo|info` with `exintro`, `explaintext`, `exsentences=4`, and
  `iiprop=url|extmetadata` (license short name, artist) for the picture's file. The spec
  names the REST page summary here; it was not used because the summary carries no license or
  author for the picture, which the sheet must show, so it would need a second request per
  sheet anyway. Files without an article are looked up on Commons.
- For a place whose article is in another language than the app's (an OpenStreetMap place
  with `wikidata=*`, or a place first found in the local wiki), `wbgetentities` with
  `props=sitelinks` and a `sitefilter` of the preferred wikis picks the article in the best
  language. If Wikidata does not answer, the sheet uses the article the place already has.
- From the build sandbox, Wikimedia answers most requests with HTTP 429 (the shared address is
  limited as an unidentified client; the recorder deliberately sends a generic agent, not the
  app's). Fixtures were recorded on 2026-12-04 with a back-off of about three minutes per
  attempt. The domains themselves are reachable.

## Stadt Wien Open Government Data (`wien` city pack)

- License CC BY 4.0, attribution "Datenquelle: Stadt Wien – data.wien.gv.at".
- Baumkataster: data.gv.at dataset `c91a4635-8b7d-43fe-9b27-d95dec8392a7`, WFS type
  `ogdwien:BAUMKATOGD`.
- Kunstwerke im öffentlichen Raum: dataset `3ff63cf5-8d04-4be5-9449-96411ae9fc36`, WFS type
  `ogdwien:KUNSTWERKOGD`.
- Endpoint: `https://data.wien.gv.at/daten/geo` (WFS 1.1.0, `outputFormat=json`,
  `srsName=EPSG:4326`, bbox filter). The URLs live in the city pack, not in code.
- The Baumkataster is dense (37,298 trees in one 6 × 6-cell square of the center), so its
  `limit` is 12,000 features (about 3 MB an answer): such a square takes one cut-off answer and
  four parts, where the default of 5,000, split in quarters, took 21 requests (measured
  2026-12-05).

## Recorded places in the planner's tests

`core/wander/src/test/resources/live/` holds the places around three walks in Vienna as the
app found and scored them on 2026-12-05, for `LiveWalksTest`: the direct walk, the positions
and scores of the places and the ends of tree stretches, without names or source ids. The
places come from OpenStreetMap (© OpenStreetMap contributors, ODbL 1.0), Wikipedia and Stadt
Wien's open data ("Datenquelle: Stadt Wien – data.wien.gv.at", CC BY 4.0); the direct walks
from Valhalla on OpenStreetMap data.
