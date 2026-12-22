# Pulse

An Android app that counts your taps and swipes in every app and draws them as a heatmap of your screen, in the spirit
of WhatPulse.

**0.1.0 is a test build.** It has one page, which checks that Pulse can read your phone's touchscreen. The app itself
(per-app heatmaps, usage, history) comes next.

## What it does now

- Connects to [Shevery](https://github.com/HmnDev-Tech/shevery) or [Shizuku](https://shizuku.rikka.app), which give it
  the rights of an ADB shell without root. Android lets no ordinary app see touches in other apps.
- Counts taps, long presses and swipes in all apps, and the distance your fingers travelled, until you tap Stop. The
  counting goes on when Pulse is closed.
- Draws where you touched as a heatmap.

## Privacy

- Only totals per small square of the screen are kept: no order and no times, so what you typed can't be read back.
- Touches on the lock screen are left out.
- The counts are held in memory only and are gone when the reader ends (a restart, an update of Pulse).
- Pulse has no internet permission, so nothing can leave the phone.

## Install

Android 8.0 or newer. Get `pulse-X.Y.Z.apk` from the releases, start Shevery, open Pulse and allow it.

## Build

```
git clone --recurse-submodules https://github.com/stephenjoy98/pulse
./gradlew assembleDebug testDebugUnitTest
```

More: [how the code is laid out](docs/ARCHITECTURE.md), [contributing](CONTRIBUTING.md),
[changes](CHANGELOG.md), [other people's work in Pulse](THIRD_PARTY_NOTICES.md).

## Licence

GPL-3.0-or-later, see [LICENSE](LICENSE).
