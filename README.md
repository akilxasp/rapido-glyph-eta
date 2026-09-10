# Rapido Glyph ETA

> Your Rapido pickup countdown, visible on the back of a Nothing Phone.

[![Latest release](https://img.shields.io/badge/release-v0.4.5-EA1D2C?style=flat-square)](https://github.com/akilxasp/rapido-glyph-eta/releases/tag/v0.4.5)
![Android 16](https://img.shields.io/badge/Android-16-111111?style=flat-square&logo=android)
![Nothing Phone (4a) Pro](https://img.shields.io/badge/Nothing_Phone-4a_Pro-111111?style=flat-square)
[![MIT licence](https://img.shields.io/badge/licence-MIT-111111?style=flat-square)](LICENSE)

Rapido Glyph ETA is an experimental Android app that turns Rapido's live ride
notification into a glanceable countdown on the Nothing Phone (4a) Pro's
13×13 Glyph Matrix. It is designed for the moment when a cab is approaching
and the useful answer is simply: **how many minutes are left?**

The app reads the ETA already present in Rapido's notification, keeps the
countdown current on-device, and renders it as a compact pixel display without
requiring the phone to be unlocked.

[Download the latest APK](https://github.com/akilxasp/rapido-glyph-eta/releases/download/v0.4.5/Rapido-Glyph-ETA-v0.4.5-debug.apk)
· [View all releases](https://github.com/akilxasp/rapido-glyph-eta/releases)

## What it does

- Displays Rapido ETAs from `0–99` minutes on the 13×13 Glyph Matrix.
- Understands Android 16 Live Update values, relative ETAs such as `7 min`,
  clock times such as `arriving by 10:45 PM`, and future notification times.
- Counts down locally and expires stale ride data five minutes after arrival.
- Provides an independent `1–100%` app brightness control without changing
  Nothing OS's system-wide Glyph brightness.
- Lets you import a Glyph Museum JSON design as the resting Glyph, preserving
  its relative shading and normalising its brightest pixel to full output.
- Uses the Essential Key for an optional clock animation and manual ETA
  refresh—without holding a persistent wake lock.
- Includes a safe seven-minute simulation and redacted diagnostic export for
  testing without an active ride.

## The interaction

```mermaid
flowchart TD
    A[Rapido posts a ride update] --> B[Notification listener extracts the ETA]
    B --> C[Arrival time is stored locally]
    C --> D[13×13 frame is rendered]
    D --> E[Nothing OS displays the Glyph Toy]
```

The live notification remains the source of truth. A real Rapido ETA always
takes priority over the built-in test, and the displayed value is derived from
an arrival timestamp instead of repeatedly subtracting from an integer. This
keeps the countdown correct when Android pauses background work.

## Install and use

### Requirements

- Nothing Phone (4a) Pro
- Android 16 / Nothing OS with Glyph Toys
- Rapido passenger app

### Setup

1. Download and install the APK from the
   [latest release](https://github.com/akilxasp/rapido-glyph-eta/releases/tag/v0.4.5).
2. Open **Rapido Glyph ETA** and enable **Notification access**. The app needs
   this to read the live ETA from Rapido's notification.
3. Open **Glyph Toys** from the setup screen and select **Rapido ETA** under:
   `Settings → Glyph Interface → Flip to Glyph → Always-on Glyph Toy`.
4. Open **Developer Tools** and run the **7 min test** to confirm that the
   countdown appears on the Glyph Matrix.
5. Start a Rapido ride. When Rapido posts a supported ETA, the test value is
   replaced automatically by the live countdown.

Phone (4a) Pro exposes third-party Glyph Toys only through the Always-On
Display mode. Only one Always-on Glyph Toy can be active at a time. Nothing OS
may also apply its own AOD brightness ceiling even when the app requests the
maximum pixel value.

### Optional Essential Key refresh

Enable **Refresh with Essential Key** from the app's setup section, then allow
the dedicated accessibility service. Pressing the Essential Key shows a
vertically stacked clock inside a circular confirmation animation and
resubmits the current ETA.

The service filters hardware-key events only. It cannot read window content,
does not consume the Essential Key event, does not use the network, and does
not keep the phone awake. Android allows only one accessibility service to
filter hardware keys at a time, so it may conflict with key-remapping tools.

### Custom resting Glyph

The **Custom Glyph** section accepts Glyph Museum JSON files in either of these
layouts:

- 137 physical Phone (4a) Pro LED values, mapped into the circular 13×13 space.
- A complete array of 169 matrix values.

The first frame is used. Values are scaled proportionally so the brightest
non-zero pixel becomes `255`, then the design is saved locally. Use
**Restore built-in resting Glyph** to return to the included design.

## Privacy by design

All processing happens on the phone. Rapido Glyph ETA has no network code,
does not upload notification content, and stores only the derived ETA and app
preferences in private local storage.

| Access | Why it is used | Optional? |
| --- | --- | --- |
| Notification access | Read ETA data from `com.rapido.passenger` notifications | Required |
| Nothing Glyph SDK | Submit frames to the Glyph Matrix | Required |
| Accessibility service | Detect the Essential Key hardware event | Optional |

The default debug export redacts the captured notification payload. A separate
raw export is placed behind a warning because it may include names, phone
numbers, locations, PINs, or booking details.

## How it is built

| Layer | Responsibility |
| --- | --- |
| `RapidoNotificationListener` | Accepts notifications from Rapido only |
| `NotificationEtaResolver` / `EtaParser` | Resolves Live Update, timestamp, relative, and clock-time ETAs |
| `EtaStore` | Persists arrival timestamps, test state, brightness, and resting design |
| `MatrixRenderer` | Draws ETA digits, idle art, the stacked clock, and animation frames |
| `EtaGlyphToyService` | Owns the Nothing SDK session and submits the final 13×13 frame |
| `EssentialKeyAccessibilityService` | Provides the optional hardware-key refresh path |

The app is written in Kotlin against Android SDK 36 and Nothing's Glyph Matrix
SDK 2.0. The UI is intentionally native and lightweight, with a visual language
inspired by Nothing OS and the Doto typeface.

## Engineering choices

- **No persistent wake lock.** The countdown is reconstructed from a stored
  arrival time, while Essential Key offers a user-triggered refresh.
- **Local-first parsing.** The app reads Android notification data directly;
  there is no proxy server or account connection.
- **Frame-level brightness.** App brightness scales the matrix values before
  submission and remains separate from the device setting.
- **Safe test state.** A simulated ETA is stored separately and can never
  replace active Rapido data.
- **Defensive diagnostics.** Structured event logs make device-only SDK and
  notification failures debuggable while redacting content by default.

## Build from source

### Prerequisites

- Android Studio with Android SDK 36
- JDK 17
- Nothing Glyph Matrix SDK 2.0

1. Clone the repository and check out the version you want to build—for the
   current release, use tag `v0.4.5`.
2. Download `glyph-matrix-sdk-2.0.aar` from Nothing's official
   [Glyph Matrix Developer Kit][gdk].
3. Place it at `app/libs/glyph-matrix-sdk-2.0.aar`.
4. Open the project in Android Studio, or run:

   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   ```

The SDK AAR is proprietary and therefore is not committed to this repository.
Pushes and pull requests run unit tests only; APK assembly is an explicit
manual workflow action so routine source changes do not publish installers.

## Current scope and limitations

- Built and tested specifically for Nothing Phone (4a) Pro.
- Supports the Rapido passenger app only.
- Depends on notification fields and wording that Rapido may change.
- Requires Rapido to post a supported ETA; it does not query ride data itself.
- Glyph Toys are constrained by Nothing OS's AOD lifecycle and brightness
  policies.
- Distributed as a debug-signed APK while the project remains experimental.

If Rapido shows an ETA but the matrix does not update, copy the **redacted
debug dump** from Developer Tools and attach it to an issue. Share the raw dump
only when the exact notification wording is necessary, and remove personal
information first.

## Project status

Rapido Glyph ETA is a working personal prototype and a platform exploration—not
an official Rapido or Nothing product. Future work may include broader real-ride
notification coverage, additional ride-hailing adapters, and more custom Glyph
design tooling.

## Licence and credits

The project source is available under the [MIT Licence](LICENSE). Nothing's
proprietary Glyph Matrix SDK is not included and remains subject to
[Nothing's SDK licence][gdk-license].

The Doto title font is provided by Google Fonts under the SIL Open Font License
1.1; its licence is included at `app/src/main/res/raw/doto_ofl.txt`.

Rapido is a trademark of its respective owner. Nothing, Nothing OS, Glyph
Interface, and Glyph Matrix are trademarks of Nothing Technology Limited. This
project is independent and unaffiliated with either company.

[gdk]: https://github.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit
[gdk-license]: https://github.com/Nothing-Developer-Programme/GlyphMatrix-Developer-Kit/blob/main/LICENSE.md
