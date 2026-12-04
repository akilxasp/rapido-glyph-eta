# Any Minute Now countdown display

This narrow React surface uses the official [Dots Engine `dot-matrix` registry item](https://dotsengine.dev/r/dot-matrix.json) with its pinned UI SDK versions. Vendored source is under `vendor/`. The one vendor adaptation inlines the worker so Android doesn't have to load another URL. See DotsEngine-NOTICE.txt and the accompanying dependency licenses.

The generated HTML is committed as an Android asset so Android builds do not require Node or network access. To update it, run `npm ci && npm run build` in this folder, then copy `dist/index.html` to `../app/src/main/assets/amn/display.html`.

The display receives only validated digits and a presentation mode. It cannot read notifications or call Android APIs. Android blocks WebView network and content/file access, the bundle has a restrictive CSP, and no Javascript interface is registered. If the canvas is unavailable, the native number remains visible. The physical Glyph preview and output are both native and unaffected by the WebView.

To build a side-by-side emulator or device preview, run `./gradlew -PamnPreview assembleDebug` from the Android project root. The preview has a separate app identity and does not replace the installed release. Its notification access and Glyph selection are separate, and the demo works without either. A normal Android build keeps the existing application ID.
