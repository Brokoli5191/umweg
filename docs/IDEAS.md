# Ideas

Things that came up while building and are outside docs/SPEC.md. Nothing here is planned;
the owner decides.

- **Remember the last camera.** The plan map could open where it was left instead of the
  world view while the first location fix is pending.
- **Let the detour show where places are dense.** The greedy insertion (docs/SPEC.md,
  section 5) picks by score per added metre and stops at 8 stops. Where the direct walk passes
  many places, eight of them cost next to nothing and the cap binds before the budget does, so
  the slider hardly changes the walk. From the Rathaus to the Karlskirche at +50 %, all eight
  stops were memorials along the direct walk, and the walk used 4 of the 14 extra minutes
  (2026-12-04, with the Vienna pack only: OpenStreetMap and Wikipedia were unreachable from
  the build sandbox). A swap pass (a stop on the way out, a better one further off in) or a
  share of the budget the walk should use would spend more of it.
- **One stop per spot.** Places that stand together, such as several plaques on one
  building, are not duplicates (they have different names), and once one of them is in the
  walk, each other adds next to nothing to it. So the greedy insertion takes them together:
  from the Westbahnhof to the MuseumsQuartier, four of eight stops were at the same point
  (2026-12-04). Stolpersteine at one address are one stop since 1.0.0; for other kinds, a
  minimum distance between stops, or such places shown as one stop, would leave room for
  others. Along a street with many houses the stones can still fill a walk, one stop per
  house: a cap per walk, a lower weight or a switch for them would help. The distances of the
  bundling (50 m for one address, 10 m and at most 8 stones without one) could come from the
  city pack, since in Berlin a stone can lie 0.1 m from one of another address, and a bundle's
  sheet could open the stones' inscriptions as a list.
- **Name mixed avenues by their genus.** A stretch is named by its species only when its
  trees are of one kind. Rows of three kinds of lime could still read "Tilia".
- **Fewer router calls per plan.** A plan asks Valhalla up to five times after the direct
  walk, at one request a second. A one-off matrix request for the candidates, or a
  self-hosted Valhalla without the rate limit, would make replanning on the slider quicker.
- **A night version of the hand-drawn launcher icon.** `design/preview/app_icon.png` shows the
  spiral in light pen blue on the night paper. The delivered `design/app-icon/` has only the
  light version; a `-night` adaptive icon would need the owner's night colors as artwork.
- **Spoken announcements.** The maneuvers are announced at 100 m and 30 m as text only, as
  docs/SPEC.md (section 6) asks for v1: in the background the walk notification updates
  with the sound or vibration of its channel, and in front TalkBack reads the banner's
  instruction. A text-to-speech voice would come behind a setting, off by default.
- **A map that turns with the walker.** The navigation map stays north up. Turning it with
  the direction of travel (course up) could be an option.
- **A switch for "worth a look".** The category settings have the six switches docs/SPEC.md
  names; places that are only notable (a Wikipedia article, no other category) are always
  in. A seventh switch would let them be turned off too.
- **A walk that survives the process.** The walk lives in memory, kept alive by the
  foreground service. Should the system end the process anyway, the walk is gone; saving it
  would let the service pick it up again.
- **Positions without Google Play services.** The position comes from the fused location
  provider, as docs/SPEC.md (section 6) asks. On a phone without Play services the plan asks
  for a start instead, and a walk gets no position at all. A fallback to Android's own
  `LocationManager` would cover those phones. A build without Play services would also take
  the one library out of the APK that is not free software (the Android Software Development
  Kit License); F-Droid checks for such dependencies before it takes an app.
- **A smaller APK.** The release APK is about 54 MB, most of it some 33 MB of dex that R8 does
  not shrink yet; MapLibre's native library comes only for the two ARM ABIs. R8, and one APK
  per ABI (or an App Bundle, should Umweg go to a store), would cut that sharply. R8 needs a
  test on a real device first, so that nothing reached by reflection goes missing.
- **A link to the privacy policy in the app.** The data and attribution page in the settings
  could link to docs/PRIVACY.md.
- **Keep the screen on during a walk.** The screen goes dark on the phone's timeout, and the
  walker has to wake it to see the map. An option in the settings could keep it on while the walk
  is on screen, at the cost of battery.
- **Ask for notifications again from the settings.** After "Not now" before the first walk,
  the app never asks again, so the notifications stay off unless the user finds the system
  settings. A line in the app's settings could take them there, or ask once more.
- **Stable ids for tree-lined stretches.** A stretch's id is its lowest tree id, and the
  corridor cuts streets differently from plan to plan, so a stretch walked last week can come
  back with a new id and miss the 30-day novelty. Cutting stretches at fixed points along the
  street, or recording visits by the trees they hold, would keep it.
- **Places on a block's edge.** Rows are stored at their centre but replaced by box, so a way
  whose centre lies in one block but whose shape touches only the next can drop out of the
  cache until that block is refreshed. Replacing rows by the block that fetched them would
  keep it.
- **A quarter that is always too big.** When even a quarter of a block is too big for the
  Overpass server (it runs out of memory at its size limit), the load fails there on every
  plan: the next plan builds its blocks again from the cells that aren't fresh, asks that
  quarter again and never reaches the blocks after it. Remembering such a quarter for a
  while, or asking its cells one at a time, would let the rest of the corridor load.
- **Long `historic` ways.** A city wall or an old railway line comes back as one point at the
  centre of its bounding box, which can lie off the object; the walk then aims at that point.
  Taking the point of the way nearest the route, or only named ways, would help.
- **Places along very long walks.** A walk whose search area would cover more than 400 cells
  of the places cache (each about 1.1 by 0.7 km in Vienna) is planned without places and says
  so, so that one plan does not put hundreds of requests on the public servers. Searching only
  a band along the direct way, or spreading the requests over the walk, would give such walks
  stops too.
- **Say when positions stop coming.** During a walk the map stays on the last position when no
  new one arrives (location switched off, no signal). A note after some seconds without one
  would tell the walker that the map is no longer following.
- **Announcements after a jump back.** The announcer remembers only the maneuver ahead, so a
  position that jumps back past a turn (a poor fix) has that turn, and the one after it,
  announced again. Remembering the announced maneuvers for the whole walk would stop that.
- **Other places for screen readers.** The map gives TalkBack one action per stop, at most 31
  (Compose allows 32 on one node), the route's stops first. With "Other places" on in a dense
  city the rest can only be found by touch; a list of them, nearest first, would reach all.
- **The number of stops in the summary.** The route summary gives the length, the time and the
  extra minutes; "3 stops" would tell what the detour holds before one looks at the map.
- **Plan again after a walk that outlived the screen.** When the app is closed during a walk
  (swiped away from the recent apps, or with Back on Android 11 and older) and the walk is ended later, the plan screen
  opens empty: the plan that started the walk went with the screen. Keeping the last picks with
  the walk would bring it back.
- **Find the position again at Start.** A plan keeps the start it was made with. Started an hour
  later, the walk begins at the old place and settles through a re-route after some seconds, with
  stops chosen for the old start. Locating again when Start is tapped, and planning again if the
  walker has moved, would avoid that.
- **Clear the arrival note once seen.** The arrival notification stays until "Done" even when
  the walker opens the app from the launcher and sees the arrival screen. It could go as soon as
  the screen shows.
