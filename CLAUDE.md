# Umweg

Pedestrian directions app that deliberately takes a detour. The full product spec is `docs/SPEC.md`.

## Working rules

- Verify library versions and API details from primary sources before using them. Never guess version numbers.
- No secrets in the repo. Configurable endpoints go in `BuildConfig` fields from `gradle.properties`.
- Every milestone ends with `./gradlew assembleDebug testDebugUnitTest lintDebug` green.
- The emulator is not available in this environment. Use JVM unit tests, Robolectric for ViewModel/Room, and Compose `@Preview`s for every screen in both themes. Instrumented tests can exist but don't have to run here.
- If an external API is unreachable from the sandbox (network allowlist), write the code against recorded JSON fixtures in `src/test/resources`, and say which domain needs to be allowed.
- Never put a city name, a language-specific string, or a city's data URL in Kotlin code. They live in city packs and resources.
- Never redraw, restyle or replace the delivered artwork in `design/` (glyphs, app icon, font). Changes to it come from the owner.
- Do not add features beyond this spec without asking. List ideas in `docs/IDEAS.md` instead.
- At the end of each milestone, post a short summary: what works, what is stubbed, what is next.
