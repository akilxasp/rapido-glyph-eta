# Any Minute Now

Displays time remaining from selected app notifications on the Nothing Phone
(4a) Pro 13×13 Glyph Matrix. Formerly Rapido Glyph ETA; the Android package and
notification listener identity are retained for upgrades.

## Setup

1. Grant notification access using the app setup button.
2. Select **Any Minute Now** as the Always-on Glyph Toy in Nothing settings.
3. Tap **CHOOSE APPS**, select installed apps and save. Rapido is selected by
   default for existing users. Clearing every selection disables processing.

Search Watched apps by app name. Previously selected apps remain removable even
if they are uninstalled. If Android marks Notification access as a restricted
setting, the permission dialog links to **App info**. Open its overflow menu,
choose **Allow restricted settings**, then return to grant Notification access.
Android's
notification permission remains broad; the selection filters processing inside
this app and does not narrow the operating-system grant.

## Supported notifications

English minute/hour estimates, arrival clock times, Android Live Update short
critical text and future notification timestamps. Native countdown timers can
use their end timestamp. Count-up chronometers, percentage-only progress and
elapsed-time text are ignored. Parsing is heuristic: arbitrary wording,
non-English notifications, custom layouts and apps without explicit time data
may not work. No integration with Nothing's internal Glyph Progress parser.

Earliest upcoming deadline wins; ties use notification key ordering. Removing
an alert or changing app selection re-evaluates remaining active notifications.
Relative times are anchored to notification post time so rescanning cannot
restart a countdown. Expired estimates remain eligible for five minutes only
when no upcoming deadline exists. Estimates up to 180 minutes are supported;
the current two-digit matrix caps its display at 99 minutes.

The app shows the source app alongside the ETA. Background rescans run while
Android schedules the listener; there is no wake lock or exact-timing guarantee.

## Privacy and permissions

No Accessibility service or Essential Key capture. No Internet permission.
Notification access is Android special access, separate from ordinary app
permissions and the permission to post this app's own notifications. Android
bundles read/reply/control capabilities; the app never invokes reply,
dismissal, snooze or mode-changing operations.

Only selected app notifications are parsed. Only source package and derived
arrival/update timestamps are persisted, not notification text. Diagnostics
show that source instead of a raw notification payload. Existing legacy text
is cleared on selection changes or replaced by the next captured timed alert.

Custom Glyph JSON import, proportional brightness and the seven-minute preview
remain available. Live data takes priority over previews.

## Build

Use JDK 17 or newer, Android SDK 36 and Nothing's official
[glyph-matrix-sdk-2.0.aar](https://github.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit)
in `app/libs/` (not redistributed in source).

```sh
./gradlew testDebugUnitTest testReleaseUnitTest
```

Release signing uses `RAPIDO_KEYSTORE_FILE`, `RAPIDO_KEYSTORE_PASSWORD`,
`RAPIDO_KEY_ALIAS`, `RAPIDO_KEY_PASSWORD` environment variables. Keep credentials
outside the repository. APK assembly is manual; pushes run tests only.

Payment compatibility after Accessibility removal requires device testing.
This is an experimental app, unaffiliated with Nothing or notification sources.
Source is MIT licensed; Nothing SDK and bundled Doto font retain their licenses.

## Visual system

The goal is to know when to look again without picking up the phone. Setup shows one next step at a time, from choosing apps to connecting the Glyph. Once enabled, Home shows only the next ETA or what it’s waiting for. The permission-free sample can be stopped at any time. Settings contains watched apps, setup, a native 13×13 preview, brightness, resting art and diagnostics. See [the product and UX rationale](docs/phone-down-ux.md).

The on-screen numerals use a locally bundled Dots Engine display. The physical Glyph, notification access and countdown calculations remain native. See [display build and licensing](display-web/README.md).
