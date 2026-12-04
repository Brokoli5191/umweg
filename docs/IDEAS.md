# Ideas

Things that came up while building and are outside docs/SPEC.md. Nothing here is planned;
the owner decides.

- **Drop MapLibre's `ACCESS_WIFI_STATE` permission.** MapLibre merges it into the manifest,
  but Umweg never needs Wi-Fi state. Removing it with `tools:node="remove"` would tighten the
  permission list, once it is confirmed that MapLibre does not depend on it.
- **Remember the last camera.** The plan map could open where it was left instead of the
  world view while the first location fix is pending.
