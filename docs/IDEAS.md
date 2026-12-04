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
  leave room for others.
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
- **A block that always fails.** When Overpass cannot answer a block (it runs out of memory at
  the query's `maxsize`), nothing is stored for it, so every plan asks for it again, and the
  load stops at the first failing block, so the later blocks are never asked. Splitting a
  failing block into quarters, as is done for a truncated answer, would help.
- **Very long walks.** The cache asks for many cells at once, which is a load spike on the
  servers. Capping the number of blocks per plan, or spacing them out, would smooth it.
