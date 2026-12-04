# Data sources

Every external service Umweg talks to, with its usage policy as checked on the date given.
Re-check a policy before relying on a change in behavior, and update this file when it moves.
If a policy forbids how the app uses a service, the integration stops until that is resolved.

All requests carry `User-Agent: Umweg/<version> (github.com/Brokoli5191/umweg)`
(`core/data/.../net/UserAgent.kt`). All endpoints are configurable in `gradle.properties`
(`umweg.*`) and reach the code through `BuildConfig`, so a self-hosted instance needs no code change.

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
- Attribution: `© OpenMapTiles © OpenStreetMap contributors`, always visible on the map
  (text label plus MapLibre's attribution control). The text lives in the style metadata.
- The styles in `app/src/main/assets/styles/` are derived from OpenFreeMap's *positron*
  style by `tools/map-styles/derive_map_styles.py`.

## Photon (photon.komoot.io)

- Terms: <https://photon.komoot.io/>: free to use for projects, "please be fair"; heavy use is
  throttled; no availability guarantee.
- Umweg debounces typing and sends one request at a time, biased to the current location,
  with `lang` set to the app language.
- Nominatim is not used for autocomplete; its policy forbids it.

## FOSSGIS: Valhalla (valhalla1.openstreetmap.de) and Overpass (overpass-api.de)

- Terms: <https://www.fossgis.de/arbeitsgruppen/osm-server/nutzungsbedingungen/>.
- Attribution as ODbL and the OSMF guidelines require, plus a link to
  <https://www.openstreetmap.org/fixthemap>.
- A valid User-Agent that identifies the app (a library's agent is not enough); an HTTP
  Referer where technically possible.
- At most 2 parallel downloading connections; routing at most 1 request per second.
- Service URLs should not be hard-coded in the app (they are configurable, see above).
- Apps must publish an operator contact e-mail address that is easy to find on the app's
  website and store listings. **Open: the owner decides which address goes in the README
  before the first release.**
- Commercial use only if the services are not a substantial part of an online offering; no
  bulk downloads; no availability guarantee, permission revocable.
- Overpass public instance guidance (<https://dev.overpass-api.de/overpass-doc/en/preface/commons.html>):
  roughly 10,000 requests and under 1 GB per day per user; quotas answer with HTTP 429.
  Umweg sends one bounded query with a timeout per route corridor and caches POIs for 7 days.

## Wikipedia / Wikimedia

- User-Agent policy: <https://foundation.wikimedia.org/wiki/Policy:Wikimedia_Foundation_User-Agent_Policy>
  (`<client>/<version> (<contact URL or e-mail>) <library>/<version>`).
- API usage guidelines: <https://foundation.wikimedia.org/wiki/Policy:Wikimedia_Foundation_API_Usage_Guidelines>:
  follow the User-Agent policy, honor rate limiting, no concurrent load that degrades the
  service, no spreading requests over several agents, respect the content licenses when
  showing or caching content.
- Extracts are CC BY-SA: the detail sheet names Wikipedia, links the article and states the
  license. Images keep the license of their Commons file.

## Stadt Wien Open Government Data (`wien` city pack)

- License CC BY 4.0, attribution "Datenquelle: Stadt Wien – data.wien.gv.at".
- Baumkataster: data.gv.at dataset `c91a4635-8b7d-43fe-9b27-d95dec8392a7`, WFS type
  `ogdwien:BAUMKATOGD`.
- Kunstwerke im öffentlichen Raum: dataset `3ff63cf5-8d04-4be5-9449-96411ae9fc36`, WFS type
  `ogdwien:KUNSTWERKOGD`.
- Endpoint: `https://data.wien.gv.at/daten/geo` (WFS 1.1.0, `outputFormat=json`,
  `srsName=EPSG:4326`, bbox filter). The URLs live in the city pack, not in code.
