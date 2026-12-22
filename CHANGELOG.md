# Changelog

Everything that changes in Pulse, newest first. Versions follow [Semantic Versioning](https://semver.org): the first
number goes up when something you rely on stops working the same way, the second for new features, the third for fixes.

## [0.1.1] - 2026-12-22

### Fixed

- "Starting the touch reader" could stay on screen forever. The reader now starts even if the phone won't say whether
  it's locked, and if there's no answer in 20 seconds the page says so and lets you try again.

### Added

- Copy report includes the Shevery version and, when the reader didn't start, what Shevery logged about it.

## [0.1.0] - 2026-12-22

### Added

- A test build, to find out whether Pulse can read the touchscreen on your phone. It connects to Shevery (or Shizuku),
  counts taps, long presses and swipes in every app until you stop it, and draws them as a heatmap.
- Touches on the lock screen are left out, only totals per small square of the screen are kept (in memory, gone when
  the reader stops), and the app has no internet permission.
- Copy report puts what the phone's touchscreen reported on the clipboard, without any positions.
