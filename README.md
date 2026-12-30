# Pulse

An Android app that counts your taps and swipes in every app and draws them as a heatmap of your screen, in the spirit
of WhatPulse.

**Pulse is still a test version.**

## What it does now

- **Counts** taps, long presses and swipes in every app, and how far your fingers travelled, also while Pulse is closed.
  It needs [Shevery](https://github.com/HmnDev-Tech/shevery) or [Shizuku](https://shizuku.rikka.app), which give it the
  rights of an ADB shell without root: Android lets no ordinary app see touches in other apps. After a restart, exact
  counting goes on once Shevery runs.
- **Basic mode**, if you turn it on: goes on counting touches after a restart, or whenever Shevery isn't connected, through
  Android's accessibility access. Exact counting takes over by itself once Shevery is back. Places are approximate (the middle
  of the button you pressed or the list you scrolled, if the app tells), only the first finger of several counts, and keys, finger
  travel, the charger and the battery aren't recorded. Heatmaps leave the approximate places out unless you include them.
- **Today**: touches so far, compared with your usual by this time, finger travel, screen time, unlocks, the hours of
  the day and your most touched apps.
- **Heatmap** of where you touch: all apps or one, today, the last 7 or 30 days or all time, upright or sideways, taps or
  swipes; and of the keyboard, by key.
- **Apps**: by touches, time, touches a minute or how often you opened them, with a page for each: its own heatmap, how
  much is swiping, finger travel, day by day. You can leave apps out of the counts.
- **Records**: your busiest day and hour and longest day of scrolling; finger travel, screen time and unlocks by day, week,
  month, year and of all time; and the screen, the charger and the battery on any day, week or month, picked from a calendar or
  dragged to, as an overview or in detail. A detailed day can be pinched, and held to see which app was open.
- **Report** by the hour, day, week or month, to save as CSV or PDF or to share.
- **Keyboard**: how often you press each letter, digit, Space, Backspace, Shift, Enter, comma and full stop, added up per
  day and shown as a share of all. Never the order, the words or the app, and nothing on number pads. Works with
  keyboards that tell a screen reader where their keys are; Space, Backspace, Shift and Enter need their English names.
- **Backup**, if you sign in with Google: every 6 or 12 hours, daily or weekly and when you open Pulse, or by hand. After reinstalling, Restore
  brings your counts back.
- **Several devices** in one account: look at each device's counts, or at all of them added up. Heatmaps are shown per
  device, since screens differ.
- **Localization**: how dates are written, the same in my other apps on the phone if you like (Settings → Localization).
- **Updates** from this page's releases, by hand or automatically.
- **Winter**: from December to February snow falls over the pages and piles up slowly on the cards. It
  follows the phone's tilt, and slides and tumbles off past 60° (Settings → Look and feel →
  Winter turns it off or on).

## Privacy

- Pulse keeps totals per hour, per app and per small square of the screen. It doesn't keep single touches, their order or
  their exact time, so what you typed can't be read back. Taps on the keyboard are part of the heatmap.
- Touches on the lock screen are left out, and so are those in the lower part of the screen (all of it when it's turned)
  while a password or PIN box is open.
- Basic mode's accessibility access could read the screen. Pulse uses it to learn that the screen was touched, where the
  button you pressed or the list you scrolled is, which app is in front and whether a password box is open. It doesn't look at texts.
- Screen time, opens and unlocks come from Android's usage history, if you allow it.
- When the screen and the charger went on and off, which app was open and the battery's level are kept by the minute, for
  the graphs in Records. They only go into your backup if you turn that on.
- You can delete a day, an app or everything in Settings, Privacy, Delete counts. The next backup removes it there too.
- Counts stay in Pulse's private storage unless you sign in. Then the same totals, with the names of the apps, your
  devices' names and models, also go to a Firebase database, where only you can read them. You can delete them there, or
  sign out, at any time.
- Other apps on the phone can read one choice from Pulse: how dates are written, so that my apps can have the same. Turn off
  Settings, Localization, Same in all my apps and they can't.
- Besides the backup, Pulse uses the internet to ask GitHub for updates and for the list of my other apps. There are no
  ads and no tracking.

## Install

Android 8.0 or newer. Get `pulse-X.Y.Z.apk` from the releases, start Shevery, open Pulse and allow it. Without
Shevery, turn on Basic mode in Settings, Counting.

## Build

```
git clone --recurse-submodules https://github.com/stephenjoy98/pulse
./gradlew assembleDebug testDebugUnitTest
```

Backup needs a Firebase project of your own: add an Android app `io.github.stephenjoy98.pulse` with your signing key's
SHA-1, turn on Google sign-in, make a Firestore database, publish [firestore.rules](firestore.rules), and put
`google-services.json` in `app/`. Without it Pulse builds and works, only without backup.

More: [how the code is laid out](docs/ARCHITECTURE.md), [contributing](CONTRIBUTING.md),
[changes](CHANGELOG.md), [other people's work in Pulse](THIRD_PARTY_NOTICES.md).

## Licence

GPL-3.0-or-later, see [LICENSE](LICENSE).
