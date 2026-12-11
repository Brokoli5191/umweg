# Umweg

[![CI](https://github.com/Brokoli5191/umweg/actions/workflows/ci.yml/badge.svg)](https://github.com/Brokoli5191/umweg/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/Brokoli5191/umweg)](https://github.com/Brokoli5191/umweg/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
[![Android 9+](https://img.shields.io/badge/Android-9%2B%20(API%2028)-green)](#install)

Umweg is a walking app for Android that takes the long way round on purpose. Tell it where
you're going and how much longer you're willing to walk, and it finds a route past things
worth seeing: public art, tree-lined avenues, old buildings, fountains, memorials, the odd
curiosity. It works anywhere OpenStreetMap and Wikipedia do, and better in cities that have a
city pack. The app looks like ink on paper. The glyphs and the launcher icon are drawn by
hand, and all its text is in a font made from the author's handwriting, except on the map and
in the license texts.

<p align="center">
  <img src="docs/images/hero.png" width="300" alt="Umweg's plan screen, its text in handwriting: a walk of 1.9 km through Vienna to the Votivkirche, drawn in blue ink on a paper-coloured map, with the direct way dashed beside it and eight hand-drawn stops along it. The detour control below is set to +50 %, and the walk takes 25 minutes, 7 more than the direct way.">
</p>

## What it does

- **Plan.** Search for a destination. The walk starts where you are, or at a second address.
  A slider sets the detour: direct, or +15, +30, +50 or +80 % of the walking time. The map
  draws the walk in pen blue, the direct way as a thin dashed line, and every stop as a small
  hand-drawn glyph. Move the slider, and Umweg plans the walk again.
- **Look closer.** Tap a stop for its card: a picture when there is one, a few sentences from
  Wikipedia or the city pack, and a line saying where it all comes from, with the license.
- **Walk.** Turn-by-turn directions, and a rail along the edge of the screen that marks the
  stops and where you are. Within about 40 m of a stop, a card tells you what you're passing;
  with the app in the background, a notification does. Stray more than 30 m from the route
  for 10 seconds and Umweg plans again from where you are, keeping the stops that still fit.
  An eye button shows or hides the other places nearby.
- **Settings.** Light, dark or grey appearance (grey is white on black, with the map in
  greys); English or German; a hand-drawn or a Material launcher icon; categories on and
  off; the installed city packs; a page that credits every source of data, and one with the
  licenses of everything the app is built on.

Your position comes from Google Play services; on a phone without them you can still plan a
walk from an address, but not follow it.

## Install

1. Download `umweg-v<version>.apk` from the [latest release](https://github.com/Brokoli5191/umweg/releases/latest).
2. Open the file. Android asks you to allow installs from the browser or file manager you used; allow it for that app.
3. Install.

You need Android 9 or newer. An update installs over the old version and keeps your data.

To check the download, run `apksigner verify --print-certs` on the APK and compare the
SHA-256 certificate fingerprint with the one in the release notes.

## How the detour works

Umweg first asks for the direct walk, which takes time T0. With a detour of, say, 30 %, the
walk may take T0 × 1.3. Umweg looks for places only inside an ellipse around start and
destination, sized so that a stop inside it could still fit that budget. Each place gets a
score: the weight of its category, raised by what there is to show (a picture, a text in your
language, an entry picked by hand for the city pack) and lowered if you were there in the last
30 days. Then the stops go in one at a time, best score per extra metre first, up to eight,
and get sorted along the way. The router draws the real walk through them. If that runs over
the budget, the weakest stop goes and Umweg asks again. At 0 % you get the direct walk, with
whatever lies right beside it.

A few rules come on top. Every stop counts 75 m for the way from the street to it and back.
Where a park fits the budget, one stop is kept for it, at its deepest point, so that short
walks lead through green too. A park that may be closed while you walk offers no stops, and a
walk that would still run through it is asked for again around it. Stumbling stones are never
stops, but the ones within 15 m of the walk are drawn on the map. And the router is asked to
prefer footpaths and living streets to the pavement of a big road.

```mermaid
flowchart TD
    direct["Direct walk<br/>A → B takes T0"] --> budget["Budget Tmax =<br/>T0 × (1 + detour)"]
    budget --> corridor["Places in an<br/>ellipse around<br/>A and B"]
    corridor --> score["Score: category,<br/>richness, novelty"]
    score --> pick["Insert stops by<br/>score per extra<br/>metre, up to 8"]
    pick --> order["Order them<br/>along A → B"]
    order --> route["Route through<br/>the stops"]
    route -->|longer than Tmax| drop["Drop the<br/>weakest stop"]
    drop --> route
    route -->|fits| walk["The walk"]
```

The planner is plain Kotlin in `core/wander`, with unit tests. Section 5 of
[docs/SPEC.md](docs/SPEC.md) has the details.

## Cities

Places come from OpenStreetMap and Wikipedia everywhere. A city pack adds the city's own open
data and places picked by hand.

| City | Pack | What the pack adds |
|---|---|---|
| Vienna | [`wien`](app/src/main/assets/cities/wien/README.md) | Street and park trees from the city's tree inventory, for tree-lined avenues. Public art, memorials, plaques and fountains. Both from Stadt Wien Open Government Data. Three curated places in the first district. |

To add a city, see [docs/ADDING_A_CITY.md](docs/ADDING_A_CITY.md).

## Data and licenses

| Source | Used for | License |
|---|---|---|
| [OpenStreetMap](https://www.openstreetmap.org/copyright) | map data, places, search, walking routes | ODbL 1.0 |
| [OpenFreeMap](https://openfreemap.org) | map tiles | ODbL, © OpenMapTiles |
| [Photon](https://photon.komoot.io) by komoot | search | ODbL |
| [Valhalla](https://github.com/valhalla/valhalla) on [FOSSGIS](https://www.fossgis.de) servers | walking routes and directions | ODbL |
| [Overpass API](https://overpass-api.de) on [FOSSGIS](https://www.fossgis.de) servers | places from OpenStreetMap | ODbL |
| [Wikipedia](https://www.wikipedia.org) | texts about places | CC BY-SA 4.0 |
| [Wikimedia Commons](https://commons.wikimedia.org) | pictures | the license of each file, shown with it |
| [Wikidata](https://www.wikidata.org) | links between the sources | CC0 1.0 |
| [Stadt Wien](https://data.wien.gv.at) (`wien` pack) | trees, public art | CC BY 4.0 |

The app credits all of them on its data and attribution page, and each stop's card names its
own source and license. The services' terms, and how Umweg keeps to them, are in
[docs/DATA_SOURCES.md](docs/DATA_SOURCES.md).

Umweg has no accounts, ads or analytics, and each service gets only what it needs to answer.
The router sees the start, the stops and the destination. The search sees what you type and
where you are, or where the map is. The map sees the area on screen, and the place sources see
the area around your start and destination. Wikipedia sees which places you open and the
stops you pass on a walk. Apart from that, and from what Google Play services does to find
your position, nothing leaves the phone.
[docs/PRIVACY.md](docs/PRIVACY.md) has the details, including what stays on the phone and
what happens to it in a backup.

## Building

You need JDK 21 and the Android SDK with platform 37.2 and build tools 36.0.0:

```sh
"$ANDROID_HOME/cmdline-tools/latest/bin/sdkmanager" "platforms;android-37.2" "build-tools;36.0.0"
./gradlew assembleDebug                  # app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest lintDebug
```

Besides the app's logic, the unit tests check that every character of every string is in the
hand font, that the colors keep their contrast, that city packs match their schema and that
no text the user sees is written into the code. The service endpoints are in
[gradle.properties](gradle.properties) (`umweg.*`), except the city data endpoints, which are
in the city packs (`app/src/main/assets/cities/`); to use your own instances, change them
there. They need a public HTTPS address: Android blocks plain HTTP for this app, and Android 17
asks apps for a local-network permission (`ACCESS_LOCAL_NETWORK`) that Umweg doesn't request.

CI builds a debug APK from every push. Open the run in the Actions tab; the APK is under
Artifacts for 14 days. Downloading it needs a GitHub login. Debug and release builds are
signed with different keys, so Android won't install one over the other: uninstall one before
installing the other. Every CI run signs with a debug key of its own, too, so one CI APK
won't install over another either: uninstall first.

## Documentation

- [docs/ADDING_A_CITY.md](docs/ADDING_A_CITY.md): a city pack, from finding the data to
  testing it.
- [docs/TRANSLATING.md](docs/TRANSLATING.md): a new language.
- [docs/DATA_SOURCES.md](docs/DATA_SOURCES.md): the services, their terms and how the app
  uses them.
- [docs/ASSETS.md](docs/ASSETS.md): the glyphs, the icons and the font, and how the build uses
  them.
- [docs/PRIVACY.md](docs/PRIVACY.md): what each service receives, what stays on the phone, and
  backups.
- [docs/SPEC.md](docs/SPEC.md): the full product specification.
- [docs/IDEAS.md](docs/IDEAS.md): ideas that are not part of the app yet.

## License

- The code is free software under the [GPL-3.0](LICENSE), with one
  [additional permission](licenses/GPL-3.0-play-services-permission.txt): it may be passed on
  combined with the Google Play services client libraries, which are not free software.
- The glyphs and the app icon are © Brokoli5191 under
  [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/); see
  [design/LICENSE](design/LICENSE).
- The font "Umweg Hand" is © Brokoli5191 under the
  [SIL Open Font License 1.1](licenses/UmwegHand-OFL.txt).
- The data keeps the licenses of its sources, listed above.
- The libraries in the APK keep theirs. Most, AndroidX and Kotlin among them, are under
  Apache 2.0; MapLibre Native is under BSD 2-Clause, Protocol Buffers (inside DataStore) under
  BSD 3-Clause, and Google Play services under the Android Software Development Kit License.
  The app lists each library with its license, and the notices of the open-source code
  inside Play services, on its open-source licenses page (settings, then data and
  attribution). The build collects them; a library under a license it doesn't know stops the
  build.

## Contributing and contact

Bugs and ideas are best filed as [GitHub issues](https://github.com/Brokoli5191/umweg/issues).
New city packs are welcome; [docs/ADDING_A_CITY.md](docs/ADDING_A_CITY.md) explains how.
Translations follow [docs/TRANSLATING.md](docs/TRANSLATING.md).

E-mail: [brokoli5191@gmx.de](mailto:brokoli5191@gmx.de).
