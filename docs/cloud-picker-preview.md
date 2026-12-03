# Any Minute Now Cloud Preview

This preview starts from the v0.4.5 GitHub branch, not the newer redesign. It has its own Android package, `dev.akil.rapidoglyph.cloudpreview`, so it can be installed next to both the existing app and the redesigned Mac preview.

Open **Watched apps**, search using the app's display name, and save your selection. The app watches only those sources for supported ongoing timers and ETAs. Rapido remains the default source. Android's notification-listener permission is still required. This preview does not register an Accessibility service.

The rear display still uses the Nothing Glyph Toy. This build does not promise higher brightness, change Nothing's output limits, or post a second Live Update.

To build with Android SDK 36 and the official Nothing Glyph Matrix AAR in `app/libs`:

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
```
