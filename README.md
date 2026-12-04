# Umweg

[![CI](https://github.com/Brokoli5191/umweg/actions/workflows/ci.yml/badge.svg)](https://github.com/Brokoli5191/umweg/actions/workflows/ci.yml)
[![Latest release](https://img.shields.io/github/v/release/Brokoli5191/umweg)](https://github.com/Brokoli5191/umweg/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue)](LICENSE)
[![Android 9+](https://img.shields.io/badge/Android-9%2B%20(API%2028)-green)](#building)

Umweg is a walking app for Android that takes the long way round on purpose. Tell it where
you're going and how much longer you're willing to walk, and it finds a route past things
worth seeing: public art, tree-lined avenues, old buildings, fountains, memorials, the odd
curiosity. It works anywhere OpenStreetMap and Wikipedia do, and better in cities that have a
city pack. The app looks like ink on paper; the glyphs, the launcher icon and the handwriting
in the titles are drawn by hand.

<p align="center">
  <img src="docs/images/hero.png" width="300" alt="Umweg's plan screen: a walk of 2 km through Vienna to the Votivkirche, drawn in blue ink on a paper-coloured map, with the direct way dashed beside it and eight hand-drawn stops along it. The detour control below is set to +50 %, and the walk takes 27 minutes, 8 more than the direct way.">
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
- **Settings.** Light, dark or system appearance; English or German; a hand-drawn or a
  Material launcher icon; categories on and off; the installed city packs; a page that
  credits every source of data, and one with the licenses of everything the app is built on.

Umweg runs on Android 9 or newer. Your position comes from Google Play services; on a phone
without them you can still plan a walk from an address, but not follow it.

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
where you are, or where the map is, to put nearby results first. The map and the place sources
see the area on screen or along the walk, and Wikipedia sees which places you open. Nothing
else leaves the phone.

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
[gradle.properties](gradle.properties) (`umweg.*`); to use your own instances, change them
there.

CI builds a debug APK from every push. Open the run in the Actions tab; the APK is under
Artifacts for 14 days. It is signed with a debug key, not the release key, so it won't install
over a release. Uninstall one before installing the other.

### Releasing

[The release workflow](.github/workflows/release.yml) builds the release APK and publishes a
GitHub release with it. It starts in one of two ways:

- **Run workflow.** In the Actions tab, pick "Release", then "Run workflow". The release gets
  the `versionName` in [app/build.gradle.kts](app/build.gradle.kts), `0.1.0` for now, as tag
  `v0.1.0` on the newest commit of the branch you chose. If that tag exists, the run stops;
  raise `versionName` and `versionCode` first. GitHub shows the button once the workflow is on
  the default branch.
- **A tag.** Push a tag made of `v` and the `versionName`. The run checks that the two match.

To sign the APK, the workflow needs four repository secrets:

| Secret | Value |
|---|---|
| `SIGNING_KEY_BASE64` | the keystore file, base64-encoded |
| `SIGNING_STORE_PASSWORD` | the keystore's password |
| `SIGNING_KEY_ALIAS` | the key's alias |
| `SIGNING_KEY_PASSWORD` | the key's password |

```sh
keytool -genkeypair -keystore release.jks -alias umweg -keyalg RSA -keysize 4096 -validity 10000
base64 < release.jks | tr -d '\n'        # the value of SIGNING_KEY_BASE64
```

keytool writes a PKCS12 keystore, which has one password for the store and the key, so both
password secrets get the same value. Keep the keystore and the password somewhere safe: every
update of the app has to be signed with the same key. Without the secrets, the release gets an
unsigned APK, and its notes say so. To sign on your own machine, set `SIGNING_STORE_FILE` to
the keystore's path, plus `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` and
`SIGNING_KEY_PASSWORD`, then run `./gradlew assembleRelease`.

## Documentation

- [docs/ADDING_A_CITY.md](docs/ADDING_A_CITY.md): a city pack, from finding the data to
  testing it.
- [docs/TRANSLATING.md](docs/TRANSLATING.md): a new language.
- [docs/DATA_SOURCES.md](docs/DATA_SOURCES.md): the services, their terms and how the app
  uses them.
- [docs/ASSETS.md](docs/ASSETS.md): the glyphs, the icons and the font, and how the build uses
  them.
- [docs/SPEC.md](docs/SPEC.md): what the app is meant to be.
- [docs/IDEAS.md](docs/IDEAS.md): ideas beyond that, for the owner to decide on.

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

## Contact

E-mail: [brokoli5191@gmx.de](mailto:brokoli5191@gmx.de). Bugs and ideas are best filed as
[GitHub issues](https://github.com/Brokoli5191/umweg/issues).
