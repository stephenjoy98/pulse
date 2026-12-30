# Changelog

Everything that changes in Pulse, newest first. Versions follow [Semantic Versioning](https://semver.org): the first
number goes up when something you rely on stops working the same way, the second for new features, the third for fixes.

## [0.16.0] - 2026-12-30

### Added

- **Localization** in Settings: choose how dates are written, from six ways. They start as 2028-01-31.
- **Same in all my apps**: the date format you choose is used by my other apps on this phone too, once they have this page. No account needed, and one switch turns it off.

### Changed

- **Vibrations are stronger**, and you feel a sheet coming up and an update downloading, until it's ready or didn't work.
- **Swiping back** keeps the page solid under your finger, smaller, over the page you go back to. A tap right after going back counts at once.

## [0.15.1] - 2026-12-29

### Fixed

- A tap right after going back no longer presses something on the page you just left.
- The search box lets go when the keyboard is hidden, so the keyboard doesn't come back by itself.

## [0.15.0] - 2026-12-29

### Added

- **Basic mode**: Pulse goes on counting after a restart, until Shevery has wireless debugging again, and whenever Shevery drops out. Then exact counting takes over by itself, and nothing is counted twice. It's off until you turn it on: Pulse offers it once, and it's in Settings, Counting.
- Basic mode counts taps, swipes and long presses per app and hour, with approximate places. It can't count keys or finger travel, and leaves out the lock screen and passwords as always.
- A switch on the Heatmap page to include Basic mode's approximate places. It's off, so heatmaps stay exact.
- The connection icon has a blue dot in Basic mode; tap it to see how to get exact counting back.

## [0.14.0] - 2026-12-28

### Changed

- **The winter snow behaves like snow**: it falls where the phone tilts and piles up slowly on the cards. Tilt the phone far and
  part of it slides along the card while part crumbles and falls; tilt the other way and it all turns round.
- **What's new in an update is easier to read**: the notes have a box of their own with a scrollbar.
- **Vibrations feel clearer**: good news rises, bad news is heavy, and phones without fine vibration get short clicks instead of a
  buzz. Sliding along a graph gives a soft tick, and anything that asks before deleting warns you once.
- **The dock is the one all my apps have**: its tabs are as wide as your screen allows, so they're easier to hit.

## [0.13.2] - 2026-12-28

### Changed

- **Text boxes have a background** now, and the search for apps is a filled pill with a cross to clear it, the same as in all
  my apps.

## [0.13.1] - 2026-12-27

### Fixed

- **App icons in About are up to date**: when one of my apps gets a new icon, the list shows it the next time you open About. It
  could take a week.

### Removed

- Cookbook Recipes from the list of my apps, while it's still work in progress.

## [0.13.0] - 2026-12-23

### Added

- **Frequency** in Backup: back up every 6 or 12 hours, daily or weekly. It was always daily.
- Storage in Backup has bars that show how full your phone and the free cloud space are.
- **A winter theme**, as in my other apps: snow falls slowly over the pages and settles on the cards. It's on by itself from
  December to February; Settings → Look and feel → Winter turns it off or on.

### Changed

- **The account page is the same in all my apps**: your picture, name and email at the top, then Backup and Devices, and Sign out on its own.
- **So is the Backup page**: one card for backing up, with all its switches, and one for storage. Back up by itself is now called
  Back up automatically.

### Removed

- The Vibration switch in Look and feel. Buttons and switches always give their buzz now, unless touch feedback is off in your
  phone's own settings.

## [0.12.0] - 2026-12-23

### Changed

- Hour by hour: the week's squares are in one colour, orange, from few to many touches, with a bar below that says so. The
  PDF uses the same orange.

## [0.11.0] - 2026-12-23

### Added

- Keyboard: Space, Backspace, Shift, Enter, comma, full stop and the digits are counted too, from this version on. Like
  letters: only the number per day, never the order or the app, and nothing in password boxes. Number pads are left out,
  as PINs, codes and card numbers are mostly typed there.

### Changed

- Keyboard: each key shows its share of all keys pressed, like 12.2%, instead of a number.
- How Pulse counts opens once more, as more is counted. No key is counted until you have closed it.

## [0.10.0] - 2026-12-23

### Added

- Records: look at any day, week or month. Tap the date for a calendar, or drag the graphs sideways, now in Overview too.
- Records, Month: a bar for each day in Overview; in Detailed a column for each, with midnight at the top, and the
  battery's lowest and highest level.
- Heatmap: the keyboard, next to the screen.

### Changed

- A new icon.
- Records: Overview and Detailed are a menu under Day, Week and Month, with the date beside it. Overview's graphs are on
  cards.
- Records: a week is now from Monday to Sunday, as in the totals, not the last seven days.
- Darker greys in the graphs, and time still to come or not known is darker than time off.
- The keyboard is teal, brighter for letters pressed more often, also in the list under it.

## [0.9.0] - 2026-12-22

### Added

- Records, Totals: finger travel, screen time and unlocks by day, week, month, year and of all time. Drag the graphs
  sideways for earlier days; hold and slide to read one bar in all three.
- Records, Through the day, Detailed: one line of time for the screen, the charger and the battery. Drag it back past
  midnight, pinch to look closer, and hold and slide to see the time, the app that was open and the battery's level.
  Apps go back about a week, to what Android still remembers.
- Records: the battery's level, also in Overview and by week. It's recorded from this version on, while Pulse is counting.
- Which app was open when, and the battery's level, are kept by the minute and stay on this phone, unless you turn on
  "Include times and battery" in Backup. This was "Include screen and charger times"; if you had it on, they're included.

### Changed

- New colours. Heatmaps, the keyboard and the hourly report go from purple and blue for few over green and yellow to red
  for many. Bars are blue, with the highest in red. The battery is green when full and red when nearly empty.
- Records has a new icon in the dock.

## [0.8.0] - 2026-12-22

### Added

- Privacy, Delete counts: delete a day, an app or everything from this phone, after a question. The next backup deletes it
  from your account too.

## [0.7.0] - 2026-12-22

### Added

- Records: when the screen was on and off, and when the phone was on and off the charger, for today or the last seven
  days. Overview shows it at a glance; Detailed shows every stretch where it was. The screen's last days come from
  Android's history. The charger is recorded from this version on, while Pulse is counting; time it can't know is left
  empty.
- Backup: these times are kept by the minute and stay on this phone unless you turn on "Include screen and charger times".

### Changed

- Heatmaps are sharper: squares half as wide and high, about 1 mm, and less blur. Touches from before are spread over
  the new squares, so the full detail comes with new touches.

### Removed

- Records: milestones.

## [0.6.0] - 2026-12-22

### Added

- Keyboard: how often you press each letter, by day, week, month or all time. Only the number per day is kept, never the
  order, the words or the app, and nothing in password boxes. It needs a keyboard that tells where its letters are; if
  yours doesn't, the page says so. Words you swipe aren't counted.
- How Pulse counts: what is counted, what is never kept and where it stays. It opens once, and no letter is counted
  before you have closed it. Later it's in Settings, Privacy.
- Settings, Counting: turn counting letters off.
- Backup: letters stay on this phone unless you turn on "Include letter counts".

## [0.5.0] - 2026-12-22

### Added

- Report: touches, taps and swipes, screen time and top app by the hour, day, week or month. A grid shows which hours of
  the week you touch the phone most, and arrows go back to earlier weeks. Tap "Hour by hour" on Today to open it.
- Save the report as a CSV for a spreadsheet or as a PDF, or share it.

## [0.4.0] - 2026-12-22

### Added

- Apps: every app you use, by touches, time on screen, touches a minute or how often you opened it, for the day, week,
  month or all time, with search.
- A page for each app: where you touch it, how much of it is swiping, finger travel, touches a minute, day by day, and
  time on screen. Tap an app on Today or Apps to open it.
- Records: your busiest day and hour, your longest day of scrolling, and milestones such as climbing the CN Tower with
  your finger.
- Leave apps out: "Don't count this app" on its page, or Settings, Privacy, Apps not counted.

### Changed

- Tapping an app on Today opens its page. Its heatmap is one tap further.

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
