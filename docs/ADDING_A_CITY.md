# Adding a city

Umweg works everywhere with its global sources (OpenStreetMap, Wikipedia, the curated list). A
city pack adds what only the city publishes: a tree inventory, public art, monuments. Most
cities need no Kotlin code; a pack is a folder of JSON that names generic adapters and maps
their fields.

## 1. Find the data

Look for the city's open data portal first, then the national one (data.gv.at, GovData,
data.gouv.fr, data.gov, …). Useful data sets, in order of value:

- a **tree inventory** (street and park trees with position, ideally species and planting year),
- **public art** and monuments, memorial plaques, fountains,
- listed buildings or other heritage registers with a point per object.

For each data set, note the license, the attribution text the city asks for, the page that
describes the data set, and the service that serves it.

## 2. Check the license

Only open licenses that allow redistribution in an app with attribution are usable:

| License | Usable | Notes |
|---|---|---|
| CC0, public domain | yes | Attribution is still polite: add it. |
| CC BY 3.0/4.0, DL-DE BY 2.0, Licence Ouverte 2.0, OGL v3 | yes | State the attribution text exactly as the publisher words it. |
| ODbL | yes | Share-alike applies to the database, not to the app. Attribution required. |
| CC BY-SA | yes | Attribution plus license name and link. |
| CC BY-NC, CC BY-ND, "for personal use", no license | **no** | Do not add the source. |

Read the data set's own page, not only the portal's default: some portals put a portal-wide
license in the footer and a different one on the data set. If the terms ask for a specific
wording ("Datenquelle: Stadt Wien – data.wien.gv.at"), put that wording in `notice` and
`attribution[].text` verbatim. Note the date you checked in the pack's `README.md`.

Also check the **service's** terms (rate limits, required User-Agent, API keys). Umweg sends
one bounded request per corridor and caches the result for 7 days. A source that needs a key
cannot be shipped: keys do not belong in the repository.

## 3. Pick the adapter

| Service | `type` | What Umweg sends |
|---|---|---|
| OGC WFS that can answer GeoJSON | `wfs-geojson` | `service=WFS&version=1.1.0&request=GetFeature&typeName=<layer>&outputFormat=json&srsName=EPSG:4326&bbox=<w>,<s>,<e>,<n>,EPSG:4326&maxFeatures=<limit>` |
| ArcGIS FeatureServer / MapServer layer | `arcgis-featureserver` | `<url>/query?where=1=1&geometry=<w>,<s>,<e>,<n>&geometryType=esriGeometryEnvelope&inSR=4326&spatialRel=esriSpatialRelIntersects&outFields=*&outSR=4326&f=geojson&resultRecordCount=<limit>` |
| Socrata (SODA) | `socrata` | `$where=within_box(<geometryField>, <n>, <w>, <s>, <e>)&$limit=<limit>` |
| A static GeoJSON file | `geojson-url` | The whole file, again after `ttlDays` (default 7). |
| A static CSV file with coordinate columns | `csv-url` | The whole file, again after `ttlDays`; `delimiter` defaults to `,`. |

`params` adds query parameters or overrides the defaults above (for example `propertyName` to
ask a WFS only for the fields the mapping uses, or `outputFormat` where a server names
GeoJSON differently). `url` is the service endpoint without the parameters Umweg sets.

Try the request in a browser or with `curl` for a small box before writing the mapping, and
look at the field names in the answer.

## 4. Write the pack

Create `app/src/main/assets/cities/<id>/` with:

- `city.json`, checked against [`city.schema.json`](city.schema.json),
- `curated.json` (optional), hand-picked places, checked against [`curated.schema.json`](curated.schema.json),
- `README.md`, the sources, their licenses and when they were checked, for the next contributor.

An example with one WFS source for trees and one ArcGIS layer for public art:

```json
{
  "$schema": "../../../../../../docs/city.schema.json",
  "id": "example-city",
  "names": { "en": "Example City", "de": "Beispielstadt" },
  "languages": ["de"],
  "area": {
    "type": "Polygon",
    "coordinates": [[[11.50, 48.05], [11.70, 48.05], [11.70, 48.20], [11.50, 48.20], [11.50, 48.05]]]
  },
  "timezone": "Europe/Berlin",
  "sources": [
    {
      "id": "trees",
      "type": "wfs-geojson",
      "names": { "en": "Tree inventory", "de": "Baumkataster" },
      "url": "https://geo.example.org/wfs",
      "layer": "city:trees",
      "license": "CC BY 4.0",
      "notice": "Data: Example City open data",
      "link": "https://opendata.example.org/dataset/trees",
      "fields": {
        "id": "TREE_ID",
        "category": { "value": "tree" },
        "species": "SPECIES",
        "year": "PLANTED"
      }
    },
    {
      "id": "art",
      "type": "arcgis-featureserver",
      "names": { "en": "Public art", "de": "Kunst im öffentlichen Raum" },
      "url": "https://services.example.org/arcgis/rest/services/Art/FeatureServer/0",
      "license": "CC BY 4.0",
      "notice": "Data: Example City open data",
      "fields": {
        "id": "OBJECTID",
        "name": { "fields": { "de": "TITEL", "en": "TITLE_EN" } },
        "category": {
          "field": "KIND",
          "map": { "Sculpture": "art", "Memorial": "historic", "Fountain": "fountain" },
          "default": "art"
        },
        "description": { "field": "DESCRIPTION", "language": "de" },
        "image": "PHOTO_URL",
        "imageLicense": "PHOTO_LICENSE",
        "imageCredit": "PHOTO_AUTHOR",
        "year": "YEAR"
      }
    }
  ],
  "categoryWeights": { "fountain": 1.0 },
  "attribution": [
    { "text": "Data: Example City open data", "license": "CC BY 4.0", "url": "https://opendata.example.org" }
  ]
}
```

What the keys mean:

- `id` equals the folder name: lowercase letters, digits and hyphens.
- `names`: the city's name per language (ISO 639 codes). `languages`: the local languages,
  most used first. Wikipedia is asked in the app language, then in these, then in English.
- `area`: a GeoJSON `Polygon` or `MultiPolygon` (`[lon, lat]`) where the pack applies. A pack
  is active when the position or the route's corridor touches it, so a walk across a border
  uses both packs. A simplified, slightly widened outline is enough (the `wien` pack uses a
  convex hull of the OpenStreetMap boundary plus 200 m; keep it to a few dozen points).
- `timezone`: the IANA zone.
- `sources[].fields`: `category` is required, either a fixed `value` or a `field` with a `map`
  from the data's values to Umweg's categories (`art`, `tree`, `historic`, `curiosity`,
  `fountain`, `park`, `notable`) and an optional `default`; records whose value is not in the
  map and have no default are skipped. `name` and `description` take one `field` (in `language`, else
  the pack's first language) or `fields` per language. `image` must hold an `https://` URL;
  `imageLicense` and `imageCredit` default to the source's `license` and `notice`. Positions come from the geometry (points,
  or a representative point of lines and areas; `geometryField` for Socrata), or from `lat`
  and `lon` columns. `skip` drops records whose field has one of the listed values.
- Records of category `tree` are no stops of their own: Umweg chains them into tree-lined
  stretches, credited to the data set, and names a stretch by its `species` when its trees are
  of one kind. Cultivars in quotes and names in brackets are ignored for that
  (`Tilia cordata 'Greenspire' (common name)` counts as `Tilia cordata`), so the raw species
  field is fine. Values that are no species at all, such as a placeholder for a tree still to
  be planted, belong in `skip`.
- `limit` caps a request (default 5000). If an answer reaches it, Umweg asks again for
  smaller parts of the area, so dense centers are not cut off on one side. A WFS that says
  how many features match (`numberMatched` or `totalFeatures`) is asked in enough parts at
  once. For a dense inventory a higher limit saves requests: Vienna's trees use 12000, about
  3 MB an answer.
- `categoryWeights` overrides the default weight of a category in this city (0 to 10).
  `circuity` overrides how much longer a walk through the streets is than the straight line
  (default 1.25), for cities with unusually winding or unusually regular streets.
- `attribution[]`: the lines for the data and attribution screen.

Trees are never stops by themselves. Every source with category `tree` feeds the search for
tree-lined stretches. Where a pack has a tree source, OpenStreetMap trees are not asked for.

Never put a city's name, a city's data URL or a language-specific text in Kotlin code; all of
it belongs in the pack. If a source cannot be expressed with the adapters, a custom
`PoiSource` may be registered in code under the source's id. Treat that as the exception and
explain why in the pack's `README.md`.

## 5. Test it

`CitySchemaTest` (`core/city`) validates every shipped `city.json` and `curated.json` against
the schemas; a broken pack fails `./gradlew testDebugUnitTest`.

For the field mapping, record one real answer for a small box (a few hundred meters around a
well-known square) and test the pack against it, as `CitySourcesTest` does for `wien`:

1. Run the request from step 3 for the box and save the answer under
   `core/data/src/test/resources/fixtures/<id>/`, for example
   `wfs_trees_<square>.json`. Keep it small; ask the service only for the fields you map.
2. In a test, load the shipped `city.json` (the test JVM gets the repository root as the
   system property `umweg.rootDir`), point the source's `url` at a `MockWebServer`, serve the
   recording, and check the request (`server.takeRequest().url`) and the mapped places:
   categories, names in the right language, years, skipped records, the license and notice.
3. Run `./gradlew :core:data:testDebugUnitTest :core:city:test`.

Before opening a pull request, run `./gradlew assembleDebug testDebugUnitTest lintDebug`.
