# Any Minute Now Cloud Redesign

This cloud branch reconstructs the monochrome Android screens from the Mac-built utility preview and keeps the exact packaged Dots Engine display and its license notices. It retains the cloud picker branch’s notification reader and adds no Accessibility service. The original Mac Kotlin checkout was not available for this reconstruction.

The separate Android package is `dev.akil.rapidoglyph.cloudpreview`. Open the settings gear, then **Watched apps** to search by app name. The rear display still uses the same Always-on Glyph Toy integration. This preview does not raise Nothing’s brightness limit or publish duplicate Live Updates.

With Android SDK 36 and Nothing’s official Glyph Matrix AAR in `app/libs`, run `./gradlew testDebugUnitTest lintDebug assembleDebug`. The workflow only builds/uploads APKs on request.
