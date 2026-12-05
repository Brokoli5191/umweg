# Ideas

Things that came up while building and are outside docs/SPEC.md. Nothing here is planned;
the owner decides.

- **Drop MapLibre's `ACCESS_WIFI_STATE` permission.** MapLibre merges it into the manifest,
  but Umweg never needs Wi-Fi state. Removing it with `tools:node="remove"` would tighten the
  permission list, once it is confirmed that MapLibre does not depend on it.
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
  (2026-12-04). A minimum distance between stops, or such places shown as one stop, would
  leave room for others. Stolpersteine are the worst case: in central Vienna they are about a
  third of the OSM places in a block (659 of 2000 in a 6x6-cell block, 2026-12-05), several per
  house and often with a picture, so they can fill the stops of a walk along one street.
  Showing those at one address as one stop, or a switch for them, would leave room for others.
- **Which duplicate is the base.** When a Wikipedia record and a mapped object describe the
  same place, the one with the higher score stays and gives the stop its position, glyph and
  credit (docs/SPEC.md, section 5: keep the higher score). The ranking leaves the article out,
  since it moves over anyway, but a picture still counts: a Notable record with a lead image
  (0.9 x 1.25) beats an Art or Historic object without one (1.0), and a fountain or tree
  (0.8) or a park (0.7) without a picture loses to Notable. Ranking mapped objects first, or
  leaving pictures and texts out of the ranking as well, would keep the object's position and
  glyph; it changes the spec's rule, so the owner decides.
- **Say why a detour is the direct walk.** With nothing to visit in the corridor (no data
  there, or every source offline and nothing cached), the plan is the direct walk and the
  summary reads "direct". A short note would tell that apart from a deliberate 0 %.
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
- **A coarser position for the search.** To put nearby results first, the search sends Photon
  the exact position, or the map's center. Rounded to two decimal places (about 1 km) it
  would say less about where the user is; whether the results stay as good needs a check.
- **A smaller APK.** The universal release APK is about 77 MB: some 33 MB of dex that R8 does
  not shrink yet, and MapLibre's native library for four ABIs, about 42 MB together. R8 and
  one APK per ABI (or an App Bundle, should Umweg go to a store) would cut that sharply. R8
  needs a test on a real device first, so that nothing reached by reflection goes missing.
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
- **Very long walks.** The cache asks for many cells at once, which is a load spike on the
  servers. Capping the number of blocks per plan, or spacing them out, would smooth it.
