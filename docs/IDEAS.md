# Ideas

Things that came up while building and are outside docs/SPEC.md. Nothing here is planned;
the owner decides.

- **Drop MapLibre's `ACCESS_WIFI_STATE` permission.** MapLibre merges it into the manifest,
  but Umweg never needs Wi-Fi state. Removing it with `tools:node="remove"` would tighten the
  permission list, once it is confirmed that MapLibre does not depend on it.
- **Remember the last camera.** The plan map could open where it was left instead of the
  world view while the first location fix is pending.
- **A night version of the hand-drawn launcher icon.** `design/preview/app_icon.png` shows the
  spiral in light pen blue on the night paper. The delivered `design/app-icon/` has only the
  light version; a `-night` adaptive icon would need the owner's night colors as artwork.
