# Changelog

Everything that changes in Pulse, newest first. Versions follow [Semantic Versioning](https://semver.org): the first
number goes up when something you rely on stops working the same way, the second for new features, the third for fixes.

## [0.1.0] - 2026-12-22

### Added

- A test build, to find out whether Pulse can read the touchscreen on your phone. It connects to Shevery (or Shizuku),
  counts taps, long presses and swipes in every app until you stop it, and draws them as a heatmap.
- Touches on the lock screen are left out, only totals per small square of the screen are kept (in memory, gone when
  the reader stops), and the app has no internet permission.
- Copy report puts what the phone's touchscreen reported on the clipboard, without any positions.
