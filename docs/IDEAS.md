# Ideas

Things that came up while building and are outside docs/SPEC.md. Nothing here is planned;
the owner decides.

- **Remember the last camera.** The plan map could open where it was left instead of the
  world view while the first location fix is pending.
- **One stop per spot.** Places that stand together, such as several plaques on one
  building, are not duplicates (they have different names). Since 1.0.0 the Stolpersteine at
  one address are one stop, and a place within 30 m of a stop already chosen is not chosen,
  so they no longer fill a walk; but the walk passes the others without a word. Showing them
  as one stop would name them. Along a street with many houses the stones can still fill a
  walk, one stop every 30 m or so: a cap per walk, a lower weight or a switch for them would
  help. The distances of the
  bundling (50 m for one address, 10 m and at most 8 stones without one) could come from the
  city pack, since in Berlin a stone can lie 0.1 m from one of another address, and a bundle's
  sheet could open the stones' inscriptions as a list.
- **Name mixed avenues by their genus.** A stretch is named by its species only when its
  trees are of one kind. Rows of three kinds of lime could still read "Tilia".
- **Find the stop that makes a walk too long.** When the router's walk is longer than the
  estimate, the planner scales the estimate and drops the stops of the lowest worth until it fits.
  One stop across a river or behind a railway, where the router's way is far longer than the
  straight line, can so cost the walk most of its stops. Valhalla's legs give the length between
  each pair of stops: comparing them with the estimate would name the stop to drop.
- **Fewer router calls per plan.** A plan asks Valhalla up to five times after the direct
  walk, at one request a second. A one-off matrix request for the candidates, or a
  self-hosted Valhalla without the rate limit, would make replanning on the slider quicker.
- **A night version of the hand-drawn launcher icon.** `design/preview/app_icon.png` shows the
  spiral in light pen blue on the night paper. The delivered `design/app-icon/` has only the
  light version; a `-night` adaptive icon would need the owner's night colors as artwork.
- **More signs in the hand font.** Umweg Hand 1.100 lacks `{ }`, which could be drawn from its
  parentheses; `÷` and `±`, from its drawn bar and dots and its plus; the other Latin-1 signs,
  such as `®`, `£`, `¢`, `¥` and `²`; ĸ ŉ Ŋ ŋ ſ of Latin Extended-A; and the narrow no-break
  and thin spaces (U+202F, U+2009), which French punctuation and grouped digits use. No shipped
  string uses them (`FontCoverageTest` would name one), but data such as a place's name or text
  can, and Android then draws the sign from a system font, at that font's own size. They are the
  owner's to draw.
- **A tight line for every title that fits.** A title with letters the hand font lacks gets
  Material's line height, not the hand font's tight 1.12, because a fallback font's marks can
  reach the line above. Set at the fallback's own size, Devanagari, Vietnamese and Hebrew would
  fit the tight lines (measured at font scales 1.0 and 2.0), Thai only at 1.0, as Material's size
  is a larger share of the title's at 2.0; Tibetan would not. Measuring each title's ink once it
  is laid out would give the tight line back to the titles that fit. Tibetan over Tibetan does
  not clear even Material's line height from font scale 1.3 on: in a two-line titleLarge title
  the two lines' marks reach 9 px into each other at 1.3 and 25 px at 2.0 (xhdpi), where some
  touch. Material's own Tibetan text, at its sizes and lines, overlaps more.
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
  (androidx.core has 32 ids for a view's custom actions), the route's stops first. With "Other
  places" on in a dense city the rest can only be found by touch; a list of them, nearest
  first, would reach all.
- **Use more of a big detour once the walk has 8 stops.** The planner picks places by worth per
  extra distance and stops at 8 (docs/SPEC.md, section 5), so a long detour fills its 8 stops
  before it spends its time: in the recorded walks the plans use about two thirds of the extra
  time the slider allows, and the "one more insertion" of step 6 cannot add a ninth. Swapping a
  stop for one farther out while the walk is much shorter than the budget would use more of it.
- **The number of stops in the summary.** The route summary gives the length, the time and the
  extra minutes; "3 stops" would tell what the detour holds before one looks at the map.
- **Plan again after a walk that outlived the screen.** When the app is closed during a walk
  (swiped away from the recent apps, or with Back on Android 11 and older) and the walk is
  ended later, the plan screen opens empty: the plan that started the walk went with the screen. Keeping the last picks with
  the walk would bring it back.
- **Find the position again at Start.** A plan keeps the start it was made with. Started an hour
  later, the walk begins at the old place and settles through a re-route after some seconds, with
  stops chosen for the old start. Locating again when Start is tapped, and planning again if the
  walker has moved, would avoid that.
- **Clear the arrival note once seen.** The arrival notification stays until "Done" even when
  the walker opens the app from the launcher and sees the arrival screen. It could go as soon as
  the screen shows.
- **Place names in their own language.** A place's name has no language in the data, so a name
  with a word too long for its line (at a large font) is hyphenated by the UI language's rules,
  and TalkBack reads it in the UI language's voice. A language per name (from OSM's `name:xx`
  tags or the Wikipedia edition) would set both, as it already does for the description.
- **The language of a city's notice.** A city pack gives the notice its license asks for (Vienna's
  is German) without saying its language, so TalkBack reads it in the voice of the UI language. A
  `language` field next to the notice in the pack would let the app mark it.
- **More map while passing at large text.** At 200 % text on a 360 × 640 dp phone the walk's
  bottom bar takes about 240 dp, and the "you're passing" card keeps its least above it (its
  picture and one line of the title, without its label or category), past the half of the
  window the two may otherwise take: about 140 dp of map are left between the banner and the
  card, 80 dp on a phone on its side (gallery, `walk-passing-*-2.0-small` and `-phoneland`).
  The extra time could join the line above it when it moves under the time left ("+6 min
  detour" on one line), which would give the map back some 40 dp.
- **Say the stop passed where the card has no room.** The "you're passing" card does not show
  where the window has no room for it at its smallest, a touch target with one line of its title,
  even with the bar's distance and arrival line left out (a split screen, or a small phone on its
  side at large text, mostly under a long instruction), nor where that line, beside the map
  buttons, would not show the title's first letters. With the map moved by hand, the latter also
  happens on upright phones: 320 dp wide at font 1.8 to 2.0 and 360 dp wide at 2.0, in bands of
  window height (320 × 492–536 dp at 2.0 with a 3-button bar, as on a 480 × 800 hdpi phone;
  320 × 464–508 at 1.8; 360 × 420–464 at 2.0 without bars), and in small split screens. Beside
  the two buttons the title would get about 22 dp there, and the map attribution's "i", which
  goes a gap above the eye to give the card room, would reach under the banner: above the eye it
  needs some 132 to 144 dp between the banner and the bar. So TalkBack does not hear the card
  come up either; the stop is still on the map and among its actions. A polite live region of its
  own, or the walk's notification also while the app is in front, could say it. Another place for
  the "i", where above the eye would reach the banner, would bring the card back in those bands.
- **The chosen look from the first moment on Android 9 to 11.** Before Android 12 the system
  draws the window an app starts in from the manifest theme, in the system's night mode, before
  any of the app's code runs. A dark or grey Umweg on a light phone starts on light paper for a
  moment, and grey on a dark phone starts on night paper. Android 12 and later take the splash
  theme the app set last (UmwegActivity), on every start but the first after installing.
  `android:windowDisablePreview` would hide the wrong ground on the older versions, at the
  price of a start that shows nothing until the app has drawn.
- **Grey in the README picture.** `tools/hero` draws the picture light or dark (`dark` in
  `walk.json`); a grey one would need that key to name the look.
