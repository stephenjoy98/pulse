# Changelog

Everything that changes in Pulse, newest first. Versions follow [Semantic Versioning](https://semver.org): the first
number goes up when something you rely on stops working the same way, the second for new features, the third for fixes.

## [0.3.0] - 2026-12-22

### Added

- Sign in with Google to back up your counts: by itself every day and when you open Pulse, or by hand. Only you can read
  the backup. After reinstalling, Restore brings your counts back.
- Several devices: with Pulse on more than one, pick at the top of Today and Heatmap whose counts you see, or see all of
  them added up with each device's share. Give each device a name, hide it from the others, or remove it.
- Updates: Pulse looks for new versions on GitHub, shows what's new and installs them if you like.
- About, with everything Pulse does, the changelog and my other apps.

### Changed

- Settings is a short list. Each section has its own page: your account first, then look and feel, counting, privacy,
  updates and About.
- Pulse now uses the internet, for the backup, updates and the list of my other apps. Signed out, your counts still
  don't leave the phone.

## [0.2.0] - 2026-12-22

### Added

- Counting that lasts: touches are added up per hour and app, saved on the phone, and counting goes on while Pulse is
  closed. After a restart it goes on by itself once Shevery runs.
- Today: touches so far, compared with your usual, finger travel, screen time, unlocks, the busiest hours and your most
  touched apps.
- Heatmap: for all apps or one, for today, the last 7 or 30 days or all time, held upright or sideways, and for taps or
  swipes alone.
- Settings, in the dock, with the theme and vibration choices of the other apps.
- An icon at the top of every page shows whether counting is active. Tap it to see what's needed.

### Changed

- Typing in password and PIN boxes isn't counted at all, like the lock screen.

## [0.1.1] - 2026-12-22

### Fixed

- Pulse works on Android 17. "Starting the touch reader" stayed on screen forever there, because the way Pulse checked
  for the lock screen stopped the reader as it started.
- If the reader doesn't answer in 20 seconds for any other reason, the page says so and lets you try again.

### Added

- Copy report includes the Shevery version and, when the reader didn't start, what Shevery logged about it.

## [0.1.0] - 2026-12-22

### Added

- A test build, to find out whether Pulse can read the touchscreen on your phone. It connects to Shevery (or Shizuku),
  counts taps, long presses and swipes in every app until you stop it, and draws them as a heatmap.
- Touches on the lock screen are left out, only totals per small square of the screen are kept (in memory, gone when
  the reader stops), and the app has no internet permission.
- Copy report puts what the phone's touchscreen reported on the clipboard, without any positions.
