# Privacy policy

Umweg is a free Android app that plans a walk with a detour. This page says what the app does with your data. It applies to the version you download from the [releases page](https://github.com/Brokoli5191/umweg/releases) of this repository.

Last changed: 4 December 2026.

## Who is responsible

Brokoli5191, [brokoli5191@gmx.de](mailto:brokoli5191@gmx.de). Write to that address with any question about this page or about your data.

## What Umweg does not do

- There is no account and no sign-in.
- There are no ads, no analytics, no crash reporting and no tracking.
- The developer runs no server. Nothing is sent to the developer, and the developer cannot see your searches, walks or position.

The app talks directly to the services listed below. Their code and data are theirs, not mine.

## What each service receives

Every request goes straight from your phone to the service. Every service also sees your **IP address** and this **User-Agent**: `Umweg/<version> (https://github.com/Brokoli5191/umweg) okhttp/<version>`. The app also sends the repository address as the `Referer`. Neither contains anything about you.

| Service | What it receives | Why |
|---|---|---|
| **Photon** ([komoot](https://photon.komoot.io)) | The text you type in the search box (from two letters on, after a short pause), the app language, and your exact position, or the centre of the map if the map is zoomed in far enough and no position is known. | Search suggestions, with nearby places first. |
| **Valhalla** ([FOSSGIS](https://www.fossgis.de) server) | The start, the stops and the destination of the walk, and the app language. During a walk, if you leave the route, your position as the new start. | The walking route and the directions. |
| **Overpass API** (FOSSGIS server) | The rectangles along your route, as coordinates. Not your position, and not which place you are going to. | Places from OpenStreetMap and street trees. |
| **Wikipedia, Wikidata, Wikimedia Commons** ([Wikimedia Foundation](https://wikimediafoundation.org), USA) | The rectangles along your route, to find places with an article (in the app language, the language of the city pack and English). Then, only for a place you open, or the next place you pass during a walk: the article title or the picture's file name, and the place's Wikidata number. Pictures are loaded from Wikimedia when they are shown. | Short texts and pictures for places. The details are not looked up for every candidate. |
| **Stadt Wien open data** (`data.wien.gv.at`) | The rectangles along your route, but only where the route is in Vienna. | The tree inventory and public art of the Vienna city pack. |
| **OpenFreeMap** | The map tiles and fonts for the part of the map on screen. | The map. |

The addresses of the services are set in the app's build (`gradle.properties`) and in the city packs (`app/src/main/assets/cities/`). Today the only city pack is Vienna.

### Their privacy policies

- Photon: [komoot privacy policy](https://www.komoot.com/privacy)
- Valhalla and Overpass: the [FOSSGIS terms for its OSM servers](https://www.fossgis.de/arbeitsgruppen/osm-server/nutzungsbedingungen/) point to the [FOSSGIS privacy policy](https://www.fossgis.de/datenschutzerkl%C3%A4rung/)
- Wikipedia, Wikidata, Commons: [Wikimedia Foundation Privacy Policy](https://foundation.wikimedia.org/wiki/Policy:Privacy_policy)
- Stadt Wien: [Datenschutz at wien.gv.at](https://www.wien.gv.at/inhalt/datenschutz)
- OpenFreeMap: [privacy policy](https://openfreemap.org/privacy/)

## Location

- Umweg gets your position from the fused location provider of **Google Play services**. Google handles it under [Google's privacy policy](https://policies.google.com/privacy). Umweg does not read the position any other way: on a phone without Play services the app has no position and asks you for a start.
- The position is used on the phone, to show you on the map, to start a walk and to follow it. It leaves the phone only as the table above says: to Photon while you search, and to Valhalla as the start of a route or a new route.
- Outside a walk, the position is read while the planning screen is open. During a walk, the app reads it every second or so, also with the screen off. That runs as a foreground service with a notification, which you can end with the cross in the app or the button in the notification. The app does not ask for the "all the time" location permission.

## Permissions

| Permission | Why |
|---|---|
| Internet | To reach the services above. |
| Location (precise and approximate) | Your position as the start, and to follow a walk. Starting a walk needs the precise position; the planning screen works with an approximate one. The app asks when it needs it. |
| Foreground service, foreground service location | To keep a walk going with the screen off. |
| Notifications | The ongoing notification of a walk and the notes about places you pass. The app asks once, before the first walk. The walk works without it. |
| Network state, Wi-Fi state | Added by the map library, MapLibre, which uses them to check whether the phone is online. |

## What stays on the phone

| What | How long |
|---|---|
| **Place cache**: places, trees and place texts fetched for the areas you planned in. | Fresh for 7 days, then fetched again; if the service cannot be reached, the older copy still serves. Entries older than 60 days are deleted when the app starts. |
| **Visits**: the places you walked past, and when. | 30 days. The app uses them to prefer other places next time. Older ones are deleted when the app reads them. |
| **Settings**: the look (light or dark) and the place categories you hid. | Until you change them or delete the app's data. |
| **Picture cache**: pictures you were shown, kept by the image library (Coil) in the app's cache folder. | Size-limited; Android may clear it at any time. |
| **Map cache**: map tiles that MapLibre keeps so that the map loads faster. | Kept by the map library under its own rules, until you clear the app's storage. |

Your searches, your routes and your position are not stored.

## Backups

Android can back up an app's data to your Google account and copy it to a new phone. For Umweg:

- The **settings** are backed up.
- The **place cache** and the **map cache** are never backed up or copied.
- The **visits** are not in the Google backup. They move only in a direct device-to-device transfer to a new phone, on Android 12 and later. On Android 9 to 11 they do not move at all.

## Deleting your data

The app has no button for this. Open Android's settings, then Apps, Umweg, Storage, and choose "Clear storage" (the name varies by phone). That deletes everything above. Uninstalling the app does the same. A copy of the settings in your Google backup is managed in Google's backup settings.

Data the services hold, such as server logs, is theirs to delete. Ask them, see their policies above.

## Downloading from GitHub

GitHub's [privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement) covers the download itself.

## Changes to this policy

This page carries the date above. Every change is visible in the history of this file in the repository.
