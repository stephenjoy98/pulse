# Pulse

An Android app that counts your taps and swipes in every app and draws them as a heatmap of your screen, in the spirit
of WhatPulse.

**0.2 is a test version.** Records, reports, letter counts, backup and updates are still to come.

## What it does now

- **Counts** taps, long presses and swipes in every app, and how far your fingers travelled, also while Pulse is closed.
  It needs [Shevery](https://github.com/HmnDev-Tech/shevery) or [Shizuku](https://shizuku.rikka.app), which give it the
  rights of an ADB shell without root: Android lets no ordinary app see touches in other apps. After a restart, counting
  goes on once Shevery runs.
- **Today**: touches so far, compared with your usual by this time, finger travel, screen time, unlocks, the hours of
  the day and your most touched apps.
- **Heatmap** of where you touch: all apps or one, today, the last 7 or 30 days or all time, upright or sideways, taps or
  swipes.

## Privacy

- Pulse keeps totals per hour, per app and per small square of the screen. It doesn't keep single touches, their order or
  their exact time, so what you typed can't be read back. Taps on the keyboard are part of the heatmap.
- Touches on the lock screen are left out, and so are those in the lower part of the screen (all of it when it's turned)
  while a password or PIN box is open.
- Screen time, opens and unlocks come from Android's usage history, if you allow it.
- Everything stays in Pulse's private storage. Pulse has no internet permission, so nothing can leave the phone.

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
