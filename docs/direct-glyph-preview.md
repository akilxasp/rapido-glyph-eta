# Direct Glyph preview

This preview uses Nothing’s app-display API (setAppMatrixFrame/closeAppMatrix). It does not register a Glyph Toy. It runs alongside the older previews as dev.akil.rapidoglyph.directpreview. The notification listener owns the SDK connection only during a watched ETA or an explicitly started test. Expiration, cancellation, removing the source, disabling the rear display, and listener disconnect all release the app's matrix connection. Idle does not show a frame. There is no Accessibility service, wake lock, or extra notification.

On the 4a Pro, disable any previously selected Always-on Glyph Toy for comparison, enable notification access for Any Minute Now Direct Preview, then tap Settings → Run 7-minute test. Verify with screen on, screen locked, and face down. At roughly one minute verify that the number falls to 6. End the test and check that the matrix clears rather than reverting to an idle drawing from this app. Then repeat during a real supported ride. Live hardware behavior and brightness are controlled by Nothing OS; the build does not claim to override any brightness limits.

Build on request via Android checks → Run workflow, or run ./gradlew assembleDebug testDebugUnitTest against Android SDK 36 and the official Nothing AAR in app/libs.
