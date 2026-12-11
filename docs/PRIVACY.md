# Privacy policy

Umweg is a free Android app that plans a walk with a detour. This page says what the app does with your data. It applies to the version you download from the [releases page](https://github.com/Brokoli5191/umweg/releases) of this repository.

Last changed: 11 December 2026.

## What Umweg does not do

- There is no account and no sign-in.
- Umweg itself has no ads, no analytics, no crash reporting and no tracking.
- The developer runs no server. Nothing is sent to the developer, and the developer cannot see your searches, walks or position.

The app talks directly to the services listed below. They are run by others, under their own privacy policies (below). All connections use HTTPS.

## What each service receives

Every request goes straight from your phone to the service. Every service also sees your **IP address** and this **User-Agent**: `Umweg/<version> (https://github.com/Brokoli5191/umweg) okhttp/<version>`. The app also sends the repository address as the `Referer`. Neither contains anything about you.

| Service | What it receives | Why |
|---|---|---|
| **Photon** ([komoot](https://photon.komoot.io)) | The text you type (from two letters on, after a short pause or when you press the search key), the app language, and your position while you plan (even when you typed another start), or the centre of the map if it is zoomed in far enough and no position is known, rounded to three decimal places (about 100 m). | Search suggestions, with nearby places first. |
| **Valhalla** ([FOSSGIS](https://www.fossgis.de) server) | The start, the stops and the destination of the walk, and the app language. During a walk, if you leave the route, your position as the new start. With every walk, the same fixed settings that make it prefer footpaths and living streets. Where the walk would lead through a park that may be closed while you walk, the outline of that park from OpenStreetMap (`exclude_polygons`), so that the route goes around it. Neither tells the service anything about you that the points of the walk do not. | The walking route and the directions. |
| **Overpass API** (FOSSGIS server) | Rectangles on a fixed grid of about 1 km, covering the area around your start, your destination and the direct way between them. Only parts not fetched in the last 7 days are asked for. The exact points are not sent, but the rectangles show roughly where you start and where you are going. | Places from OpenStreetMap and street trees. |
| **Wikipedia, Wikidata, Wikimedia Commons** ([Wikimedia Foundation](https://wikimediafoundation.org), USA) | The same rectangles, to find places with an article (in the app language, the language of the city pack and English). Then, for a place you open, and during a walk for each stop as you come within about 40 m of it: the article title and the picture's file name, and the place's Wikidata number (only when needed to find the article in your language). Pictures load from Wikimedia when they are shown, including on the card of the stop you are passing. | Short texts and pictures for places. The details are not looked up for every candidate. |
| **Stadt Wien open data** (`data.wien.gv.at`) | The same rectangles, whenever the area touches Vienna. | The tree inventory and public art of the Vienna city pack. |
| **OpenFreeMap** | The map tiles and fonts for the part of the map on screen. | The map. |

The API addresses are set in the app's build (`gradle.properties`) and in the city packs (`app/src/main/assets/cities/`). The picture addresses come from Wikimedia. Today the only city pack is Vienna.

### Their privacy policies

- Photon: [komoot privacy policy](https://www.komoot.com/privacy). komoot (Germany) runs Photon; its privacy policy does not mention it.
- Valhalla and Overpass: FOSSGIS (Germany). Its [terms for the OSM servers](https://www.fossgis.de/arbeitsgruppen/osm-server/nutzungsbedingungen/) point to the [FOSSGIS privacy policy](https://www.fossgis.de/datenschutzerkl%C3%A4rung/).
- Wikipedia, Wikidata, Commons: Wikimedia Foundation (USA). [Privacy policy](https://foundation.wikimedia.org/wiki/Policy:Privacy_policy)
- Stadt Wien (Austria): [Datenschutz at wien.gv.at](https://www.wien.gv.at/inhalt/datenschutz-stadt-wien)
- OpenFreeMap: [privacy policy](https://openfreemap.org/privacy/). The operator is in Hungary and may serve the maps through Cloudflare.

## Location

- Umweg gets your position from the fused location provider of **Google Play services**. Google handles it under [Google's privacy policy](https://policies.google.com/privacy). With Google's Location Accuracy turned on, the provider sends wireless-signal and sensor data to Google, and Play services reports statistics about API calls to Google. Umweg does not read the position any other way: on a phone without Play services the app has no position and asks you for a start.
- The position is used on the phone, to show you on the map, to start a walk and to follow it. As coordinates, it leaves the phone only as the table above says: to Photon while you search, and to Valhalla as the start of a route or a new route.
- Other requests still show roughly where you are. When your start is your position, the place rectangles are around it. During a walk the map follows you, so the map tiles are those around you, and each stop you reach is looked up at Wikimedia and its picture loaded.
- Outside a walk, the position is read while the planning screen is open. During a walk, the app reads it every second or so, also with the screen off. That runs as a foreground service with a notification, which you can end with the cross in the app or the button in the notification. On Android 13 and later, if you have denied notifications, no notification shows in the drawer, but Android still lists the walk among its active apps. The app does not ask for the "all the time" location permission.
- At start-up, Android's emoji support may ask the font provider of Google Play services for an up-to-date emoji font.

## Permissions

| Permission | Why |
|---|---|
| Internet | To reach the services above. |
| Location (precise and approximate) | Your position as the start, and to follow a walk. Both need the precise position; with only the approximate one, you type in the start, and the position only helps the place search. The app asks when it needs it. |
| Foreground service, foreground service location | To keep a walk going with the screen off. |
| Notifications | The ongoing notification of a walk and the notes about places you pass. On Android 13 and later the app asks once, before the first walk. The walk works without it. |
| Network state | Added by the map library, MapLibre, to see whether the phone is online. |

## What stays on the phone

| What | How long |
|---|---|
| **Place cache**: places, trees and place texts fetched for the areas you planned in. | Fresh for 7 days, then fetched again; if the service cannot be reached, the older copy still serves. Entries older than 60 days are deleted when the app starts. |
| **Visits**: the places you walked past, and when. | 30 days. The app uses them to prefer other places next time. Older ones are deleted the next time you plan a walk; until then they stay on the phone. |
| **Settings**: the look (light, dark or grey), the place categories you hid, and a flag that the app has asked about notifications. | Until you change them or delete the app's data. Android itself keeps the app language and the launcher icon you chose. |
| **Picture cache**: pictures you were shown, kept by the image library (Coil) in the app's cache folder. | Size-limited; Android may clear it at any time. |
| **Map cache**: map tiles that MapLibre keeps so that the map loads faster. | Kept by the map library under its own rules, until you clear the app's storage. |

Your searches and routes are not stored, and neither is your position as such. But the visits and the caches show roughly where you planned and walked, and when.

## Backups

Android can back up an app's data to your Google account and copy it to a new phone. For Umweg:

- The **settings** are backed up, except the notifications flag. After a reinstall or on a new phone, the settings come back from the Google backup and the app asks about notifications again.
- The **place cache**, the **map cache** and the **picture cache** are never backed up or copied.
- The launcher icon you chose is not restored.
- The **visits** are not in the Google backup. They move only in a direct device-to-device transfer to a new phone, on Android 12 and later. On Android 9 to 11 they do not move at all.

## Deleting your data

The app has no button for this. Open Android's settings, then Apps, Umweg, Storage, and choose "Clear storage" (the name varies by phone). That deletes everything above. Uninstalling the app does the same. A copy of the settings in your Google backup is managed in Google's backup settings.

Data the services hold, such as server logs, is theirs to delete. Ask them, see their policies above.

## Contact and your rights

Brokoli5191, [brokoli5191@gmx.de](mailto:brokoli5191@gmx.de). Write to that address with any question about this page or about your data.

The developer receives none of the data above. Each service is responsible for what it receives.

An e-mail to the developer stays in the developer's mailbox and is used only to answer it. You can ask what is kept and have it deleted. A GitHub issue is public.

You can complain to the Austrian data protection authority, the [Datenschutzbehörde](https://dsb.gv.at).

## Downloading from GitHub

GitHub (USA) is responsible for the download itself. See its [privacy statement](https://docs.github.com/en/site-policy/privacy-policies/github-general-privacy-statement).

## Changes to this policy

This page carries the date above. Every change is visible in the history of this file in the repository.
