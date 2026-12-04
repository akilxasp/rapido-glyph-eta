# Build Any Minute Now Preview

The preview uses a separate app ID (`dev.akil.rapidoglyph.preview`), launcher label, and Glyph Toy entry. It does not replace the release app.

## On GitHub

On the repository's **Actions → Android checks → Run workflow** page, select a branch that contains the latest source and the preview-enabled workflow. Enable **Build and upload an installable debug APK** and **Build Any Minute Now Preview alongside the installed release**. After it finishes, the run's **Artifacts** section contains `any-minute-now-preview`. Unzip it to get the APK. It isn't a GitHub Release.

This uses GitHub's hosted runner and doesn't need the Mac. Unpushed files are not included. Pushes and pull requests on the updated workflow run tests but don't assemble or upload an APK.

GitHub's default debug key may differ from a local build's key or a previous hosted runner's key. If Android reports that the existing preview has a different signature, uninstall **Any Minute Now Preview** only before installing the new APK. This clears the preview's settings; the release app is unaffected. For repeatable in-place CI upgrades, set up a dedicated persistent preview signing key rather than using the production key.

## Locally

With Android SDK 36, Java 17 or newer, and Nothing's official Glyph Matrix AAR in `app/libs`:

```sh
./gradlew -PamnPreview assembleDebug testDebugUnitTest testReleaseUnitTest lintDebug
```

The APK is `app/build/outputs/apk/debug/app-debug.apk`. If updating the UI for the dot matrix, see `display-web/README.md` for how to rebuild its bundled offline asset.
