> Historical investigation. Essential Key, its Accessibility service and capture controls are now removed from source. The APKs described below predate that removal.

# Payment compatibility diagnostic

Status: prepared for testing; payment compatibility is not verified.

Device result: the user reports the signed, non-debuggable build still blocks
payment with this service enabled. With Rapido Glyph ETA Accessibility disabled
and Kinestop Accessibility still enabled, payment succeeded. This implicates
this service in that configuration, but does not isolate key filtering.

## Next comparison: pause capture, retain the enabled service

Developer Tools now offers **Pause Essential Key capture** / **Resume Essential
Key capture**. Capture defaults to enabled and the choice persists. Pausing
removes only the runtime `FLAG_REQUEST_FILTER_KEY_EVENTS` flag; it leaves the
service enabled and its manifest capability declaration unchanged. Nothing is
automatically changed based on the foreground app or a payment attempt.
Android documents the [key-filter flag and its required capability](https://developer.android.com/reference/android/accessibilityservice/AccessibilityServiceInfo#FLAG_REQUEST_FILTER_KEY_EVENTS).

1. Keep this app's Accessibility service enabled and capture active. Confirm
   the existing payment warning and that Essential Key refresh works.
2. Open Developer Tools and pause capture. The setup row shows **CAPTURE
   PAUSED**. Essential Key refresh is intentionally unavailable while paused;
   notification-driven ETA updates continue.
3. Copy a redacted dump. `essentialKeyCaptureEnabled=false` records the requested
   state. Confirm `essentialKeyServiceFlags` no longer includes bit `32`
   (the key-filter flag); the service capabilities should still include bit `8`.
   If the dump does not confirm these states, the comparison is inconclusive.
4. Repeat the same payment check and restart procedure used for the baseline.
   After any required restart, confirm capture is still paused and the service
   is enabled. Record the result and exact warning without personal details.
5. Resume capture, verify Essential Key refresh returns, and repeat the warning
   check to establish whether the result follows the flag state.

If the warning changes only with capture, active filtering is implicated. If
it remains, the declared key-filter capability, app identity, permission
combination or cached security state could still explain it. A capability-off
build would be a separate test and cannot provide Essential Key callbacks.
This control is for manual diagnosis, not a confirmed payment fix.

This comparison preserves Essential Key filtering, notification access, app ID,
version, rendering and all other app behavior. The release variant explicitly
disables debugging and shrinking. It is still sideloaded when installed from a
download; signing does not make it a Play Store installation.

## Signing and packaging

Use JDK 17 or newer, Android SDK 36 and the official Nothing SDK described in
the README. Keep the signing key outside the repository and back it up securely.
Use an existing private release key if one is already established. Otherwise,
create one interactively with Android Studio's Generate Signed Bundle / APK
wizard or `keytool` (do not use the public Android debug key).

For command-line signing, set these environment variables locally:

- `RAPIDO_KEYSTORE_FILE`: absolute path to the private keystore
- `RAPIDO_KEYSTORE_PASSWORD`: keystore password
- `RAPIDO_KEY_ALIAS`: signing key alias
- `RAPIDO_KEY_PASSWORD`: signing key password

No credentials belong in source control, terminal transcripts or diagnostic
exports. All four variables are required if any are supplied. Without them,
Gradle can run release tests and manifest checks, but produces only an unsigned
release APK if assembly is requested.

Run checks without packaging an APK:

```sh
./gradlew testDebugUnitTest testReleaseUnitTest processReleaseMainManifest
```

Only when a diagnostic APK is requested, with signing configured:

```sh
./gradlew assembleRelease
```

The signed result is `app/build/outputs/apk/release/app-release.apk`.
Before installation, use the Android SDK build tools to verify it:

```sh
apksigner verify --verbose --print-certs app/build/outputs/apk/release/app-release.apk
apkanalyzer manifest debuggable app/build/outputs/apk/release/app-release.apk
shasum -a 256 app/build/outputs/apk/release/app-release.apk
```

Require successful signature verification, the expected release certificate
and `false` for debuggable. Retain the certificate fingerprint and checksum
with the test notes. CI remains test-only on pushes; its existing manual APK
option still builds debug only. This procedure does not publish a release.

## Installation and data

Android normally rejects an update signed with a different certificate. The
published v0.4.5 debug APK is unlikely to share a new release key. Do not
uninstall it automatically: uninstalling erases local preferences, imported
Glyph art and ETA state. Save the original imported JSON and record brightness
and setup choices before choosing a reinstall. Never change the package ID for
this comparison: running two copies adds another variable.

## Controlled device comparison

Use the same phone, OS build, payment app/version and installation method for
both builds. Keep notification access and other settings consistent. Do not
change the UPI PIN, disable payment protections or attempt to conceal this app.

1. With the current debug build, disable downloaded Accessibility services.
   Restart if requested by the payment app and check the previously blocked
   payment flow. If it still blocks, stop attributing the block solely to this
   service; cached security state or another factor remains possible.
2. Optionally repeat with only a previously accepted Accessibility service
   enabled, then disable it again.
3. Enable only Rapido Glyph ETA's Accessibility service and repeat the same
   check. Record the exact warning and whether Essential Key refresh works.
4. After preserving local settings, install the signed release build. Restore
   the same settings and repeat the off/on comparison, including the same
   restart procedure. Copy the redacted diagnostic dump for each configuration;
   it now records `debuggable`, `installer` and `essentialKeyAccessibility`.
5. Record results below. Do not share payment credentials, PINs or account data.

| Build / certificate fingerprint | OS / payment app version | Installer | Accessibility enabled | Restarted | Warning / result | Key works |
| --- | --- | --- | --- | --- | --- | --- |
| Debug | | | None | | Not tested | |
| Debug | | | Rapido only | | Not tested | |
| Release | | | None | | Not tested | |
| Release | | | Rapido only | | Not tested | |

If only the release build works, debugging or signing identity may influence
the decision; this comparison changes both and cannot distinguish them.
If both builds fail only with Rapido Accessibility enabled, Accessibility is
implicated, but this does not prove the key-filter flag specifically is the
cause. Play internal testing would be a separate distribution comparison.

If Accessibility continues to block payments, the next product change is a
refresh tile or a supported OS key-remapping target that replaces Accessibility.
Until tested on the phone, this work is diagnostic preparation, not a confirmed
payment fix. Animation flicker is a separate issue and is unchanged here.
