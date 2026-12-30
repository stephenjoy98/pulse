# How Pulse is put together

```
app/src/main/
  aidl/…/touch/ITouchReader.aidl   what the app asks of the reader process
  java/io/github/stephenjoy98/pulse/
    PulseApp        starts Prefs, Devices, Account, Connection, the background jobs and the vibration engine
    Connection      Shevery/Shizuku: connected → allowed → reader process started; counting on/off, fetching totals
    touch/          runs in the reader process
      TouchService  the class Shevery starts by name
      TouchReader   finds the touchscreens, reads /dev/input/event*, keeps the totals until they're fetched
      Surroundings  per touch: locked? which app? turned? password box open?
      PasswordBox   finds the box being typed in, in `dumpsys input_method`   (plain Kotlin)
      KeyboardWindow  asks the open keyboard what its keys are called and where they are
      LetterCounter   which letter a tap was, and when to ask the keyboard again (plain Kotlin)
      Touchscreens  parses `getevent -p`                                      (plain Kotlin)
      TouchParser   kernel events → taps, long presses, swipes                (plain Kotlin)
      Bucket        totals of one hour, app and way of holding; Batch, Cells: their bytes (plain Kotlin)
      HeatGrid      72 x 156 squares: a finger's path, smoothing, turning      (plain Kotlin)
      AccessibilityList  adds Basic mode to Android's list of accessibility services      (plain Kotlin)
    basic/          counting without Shevery, in the app's own process
      BasicService  the accessibility service: hears of touches, asks where the pressed button is
      BasicCounter  joins "a finger landed" with what the app told about it             (plain Kotlin)
      Basic         whether it's on and counting, and the totals waiting for Collector
    data/
      Counts        a database with one device's counts, and every question the pages ask it
      DayCounts     a day of counts as it's backed up                         (plain Kotlin)
      Devices       this device and the others in the account, and which one is looked at
      Collector     moves totals from the reader to Counts
      Usage, Use    screen time, opens, unlocks from Android's usage history; Use does the sums (plain Kotlin)
      Period        Today, This week…; Today: what that page shows
      Apps          AppTotals, AppDetail, Bars: what the Apps page and an app's own page show
      Report        lines by hour, day, week or month, and the CSV         (plain Kotlin)
      Records       bests, worked out from all hours each time
      Totals        finger travel, screen time and unlocks per day, week, month, year   (plain Kotlin)
      Stretch       times something was on or off: joining, cutting, days of them, the Timeline and the Window on it (plain Kotlin)
      Battery       the battery's levels as lines, and what was used of it         (plain Kotlin)
      Prefs, AppNames
    cloud/          FirebaseGate (is there a project?), Account (sign-in), Backup, SyncWorker (as often as chosen, and on opening)
    update/         Updater, UpdateWorker, InstallReceiver: new versions from GitHub's releases
    ui/
      MainActivity  shows the current Page, what's new and updates, and refreshes while open
      ConnectionIcon  the icon at the top of every page, and the sheet that says what's needed
      BasicScreens  offers Basic mode once, and how to turn it on by hand
      DevicePicker  the pill with the device's name, and its sheet; only there with two or more devices
      SettingsScreen (the list, look, localization, counting, privacy), AccountScreens (account and backup, on app-common's `AccountPage` and `BackupPage`, and devices)
      TodayScreen, HeatmapScreen, AppsScreen (list, one app, apps not counted), RecordsScreen,
      ReportScreen (page, saving, sharing), ReportPdf (draws the PDF), UpdatesScreen, AboutScreen, HeatPicture, Palette (the colours of heatmaps and graphs), Parts (Page, the tabs of app-common's dock, cards, numbers),
      StretchGraphs, MonthGraphs, DayTimeline, TotalsGraphs, DatePicker (the graphs in Records), KeyboardScreen (also draws the letters on Heatmap),
      Report (what Copy report copies about the connection)
app/src/debug/      ReaderMain runs TouchReader from an ADB shell; FieldsActivity, DemoActivity, CloudTestActivity and
                    TestFirebase, for the emulator test
app-common/                        shared theme, tiles, icons, vibration (git submodule)
```

## Pages

`Page` (in Parts.kt) lists every page with its parent, which is where Back goes. To add one: an entry there, a line in
`App`'s `when`, and a tile that opens it. `Page.APP` is the one page whose Back depends on where it was opened. Settings is a tree
of short pages. app-common's `SettingsTree` draws the first one and fixes the order: account (with Backup and Devices
inside), look and feel, Pulse's own sections, localization, updates, About. A new section of Pulse's goes into its `group`.
A full date people see goes through app-common's `Dates.show` (`weekdayAndDate` in Parts.kt adds the weekday), so it follows Settings,
Localization. Week ranges, dates beside times, the labels of graphs and the report's narrow first column stay short; the CSV is always
ISO. My other apps read the choice through `SharedSettingsProvider`, and `MainActivity.onStart` reads theirs.
A new feature also goes into CHANGELOG, README, `FEATURES` in AboutScreen and the emulator test.

## Two processes

The app is an ordinary app and can't see other apps' touches. Shevery runs as ADB's user (`shell`, uid 2000), which may
read `/dev/input`. Through the Shizuku API the app has Shevery start `TouchService` in a process of its own with those
rights. It's a daemon: it goes on after the app is closed, and ends when Pulse is updated or Shevery stops.

1. Shevery sees Pulse start, finds its permission in the manifest and hands it a connection through `ShizukuProvider`.
2. `Connection.check()` asks for permission if needed, then binds `TouchService`.
3. `start()` passes the upright screen size; the reader lists touchscreens, opens each and gives each a thread that
   sleeps in `poll` until there's a touch.
4. `Collector.collect()` calls `take()` until there's nothing left: every 3 seconds while a page is open, else every 15
   minutes. Each batch has an id. `Counts.add` stores the id with the totals in one transaction, then `taken(id)` lets the
   reader forget them; a batch that comes twice is skipped.
5. If counting is on, `Connection` starts the reader whenever it connects, so also after a restart. `start()` leaves a
   running reader alone. Totals not fetched before a restart are lost (at most about 15 minutes).

Apps the person leaves out (`Prefs.notCounted`) are dropped by `Collector` before anything is stored, and `Usage` adds no
time for them. `Collector.leaveOut` first stores what was counted until then.

## How a touch is counted

When a finger lands, `TouchReader` asks for its `Scene` on a second thread, so the kernel's queue is never kept waiting.
When it lifts, the touch waits for that answer:

- phone locked, or Android won't say: not counted
- password or PIN box open: not counted. Asked for touches in the lower 60% of the upright screen, and for all when it's turned
- can't tell whether it's a password box, or asked more than 0.3 s late: counted without its place
- else added to the totals of (hour, app, turned). Upside down is turned back to upright, ROTATION_270 to ROTATION_90

## Basic mode

After a restart Shevery needs wireless debugging before the reader can run. Until then, if the person turned it on,
`BasicService` counts. Android starts an accessibility service by itself once the phone is unlocked.

- It counts while `Prefs.counting` is on and `Connection` is in a step where the reader can't be running (`WITHOUT`), 4 seconds
  after that began: when Pulse itself starts, Shevery needs a moment to hand over a reader that's already counting. Otherwise
  it has no window and asks for no events.
- *That* a finger landed: a window of one invisible pixel with `FLAG_WATCH_OUTSIDE_TOUCH` gets `ACTION_OUTSIDE` for the first
  finger of each touch. Android blanks its place when the touch was in another app.
- *Where*, and whether it was a long press or a swipe: from the accessibility event the app sends when a view is clicked, long clicked or
  scrolled, the middle of that view. `BasicCounter` gives it to the last touch before it. Without one it's a tap without a place.
- Left out like in the reader: touches while the phone is locked, and all touches while a keyboard is open for a password. If the app
  doesn't say what the box is for, the touch counts without its place.
- Turning it on: `TouchService.allowAccessibility` adds it to Android's list, which the shell may write. Without Shevery the person
  does it in Android's settings (`BasicSetupScreen`). There's no preference for it: `Basic.on` is whether Android runs the service.
- `BucketKey.basic` keeps its counts apart, in the database (`basic` is part of the key of `touches`) and in the backup (a list `basic`
  beside `touches`, as older versions would put both in one row and lose one). `Counts.heat` leaves them out unless `Prefs.approximate`.

## How a key is counted

The kernel only tells where a finger was, so `KeyboardWindow` asks the keyboard for its keys, through the connection
Android has for UI tests (hidden, but open to the shell). It looks at the keyboard's window only, keeps no label longer
than one character except names of keys like "Space" (`Keys`), and is open for well under a second each time.

- Only taps while a keyboard is open for a box that is known not to be for a password, and not in left-out apps.
- Counted are letters, digits and the `Keys`, stored in `letters` by the letter, the digit or the key's name. `KeyPage` drops
  what only looks like one: suggestions (too wide, or above the keys), and digits that aren't ten in a row, as on a number
  pad, where PINs, codes and card numbers are typed.
- `LetterCounter` asks again for another box, after 10 minutes, and after a key that isn't a letter or digit, until it has seen
  that this key changes nothing. In doubt a tap isn't counted.
- Added up per day of the phone's time zone, without app or hour, and written in alphabetical order.
- Nothing before the person closed "How Pulse counts" (`Prefs.howShown`) or with "Count keys" off
  (`Connection.sendLetterChoice`). When something new is counted, rename `HOW_SHOWN` in `Prefs`, so the page is shown
  again first.
- In the backup only with `Prefs.backupLetters`. Changing it uploads every day again, so turning it off removes them.

Shevery needs `com.hamondev.shevery.permission.PRIVILEGED_API` in the manifest: it serves apps that only ask for
Shizuku's permission just when its compatibility stub is installed.

## What is kept by the minute

Kept as `Stretch`es (from, to, on) of whole minutes, rounded to the nearest; time without one isn't known.

- Screen: Android's usage history, read by `Usage` together with app use, from Android 9.
- Charger: Android keeps no history apps can read, and doesn't start an app when it's plugged in. So the reader asks
  `dumpsys battery` every 15 seconds (`ChargerLog`) and hands the minutes over with the next batch. It sleeps with the phone,
  which wakes when it's plugged in or out. Nothing is known while the reader isn't running.
- Battery: the same look tells its level, kept each time it changes (`BatteryLog`, `Level`). A line is only drawn where the
  charger is known too, as nobody looked elsewhere.
- Apps: `Use` gives the times each app was in front along with the hours (`AppTime`). The first read after 0.9.0 goes back as
  far as Android's history, about a week.
- All of it in the backup only with `Prefs.backupTimes`, which works like the letters' switch. Restoring only fills what isn't known here.
- `ui/DayTimeline.kt` draws a day in detail: `Window` is the part that's seen. `Through` holds two weeks, and more once
  someone scrolls there (`throughDays` in `App`). `ui/TotalsGraphs.kt` draws the totals. Both get drags, holds and pinches from
  `graphTouch`, which leaves up and down to the page. A screen reader gets one element with words and actions instead.
- `ui/StretchGraphs.kt` holds what's shown (day, week or month, and which) and draws them as an overview or in detail
  (`Prefs.detailedGraphs`). All but the detailed day are pages side by side (`Pages`), one for each day, week or month;
  `DayGraphs` has what one of them draws. `ui/MonthGraphs.kt` draws a month, `ui/DatePicker.kt` the row with the style and
  the date, and the calendar. The greys come from `greys()` in `Palette`. The overview widens what would be too
  narrow to see and joins what's too close together (`BarPieces`); the times beside it come from the stretches themselves.

## Android quirks

- The touchscreen's coordinates don't turn with the picture and have their own range, often not the screen's pixels.
- The kernel sends only what changed: a second tap on the same spot has no coordinates.
- On Android 17 some managers (`KeyguardManager`) can't be made in the reader's process, so `Surroundings` calls the
  system services' hidden interfaces, which are open to the shell user.
- Only the box being typed in may count in `dumpsys input_method`: it lists earlier boxes too. The samples in
  `app/src/test/resources/input_method` are from Android 16 and 17 emulators.
- Usage events are kept by Android for some days only and arrive late, so the last two hours are always read again.

## Deleting counts

`Collector.delete` first stores all that's waiting, then deletes in `Counts` (`deleteDay`, `deleteApp`, `deleteEverything`) and
marks the days as changed, so the next backup replaces them, with an empty day if nothing is left. Other devices download
that like any change. Android still has its usage history, so `meta` keeps from when on it may be read again (`floor`, and
`floor:<app>`); without that, deleted screen time would be back within minutes.

## Storage and background jobs

`counts.db` (see `Counts`): `touches` per hour, app, turned and basic, with the grids as (square, count) pairs; `app_use` and
`unlocks` per hour; `letters` per day; `stretches` for the screen and charger, `app_times` and `battery`, by the minute; `meta` for the last batch and how far usage was read; `changed` and `uploaded` for the backup.
Grids from before 0.7.0 had squares twice as wide and high; the database and `DayCounts` convert them (`HeatGrid.finer`).
Every other device in the account has a file of its own with the same tables, `device-<id>.db`. Settings and the list of
devices are in the `pulse` preferences. WorkManager jobs: `collect` every 15 minutes, `backup` as often as chosen (daily at first), `update-check`
every 6 hours, and the last two also when Pulse is opened.

## Backup and devices

Firestore, readable only by its owner (`firestore.rules`): `users/{uid}/devices/{device}` with a document per device and
under it `days/{day}-{part}`, one day of UTC as `DayCounts` writes it. A device's id is random, made on first start.

- `Counts` marks every day it changes. `Backup.backUp` uploads those days, then the device's own document, then downloads
  the days other devices wrote since last time, by the server's clock.
- Each device writes only under its own id and nothing is merged. Sums over devices are made when a page asks for them
  (`Today.load`), and a heatmap is always of one device.
- After reinstalling, the phone has a new id. Until the Backup page has asked about the old backup, nothing is uploaded by
  itself (`Backup.backUpByItself`). Restore offers the backups of the same model; the phone takes that id
  over, adds what it counted since, and deletes what it uploaded under the new id. Everything is downloaded before
  anything changes, and stored in one transaction.
- Changing the format: new parts of `DayCounts` can simply be added, older versions skip them. Anything older versions
  would misread needs a higher `Backup.FORMAT`; they leave such devices out.

## Checks

`./gradlew assembleDebug testDebugUnitTest`. CI also runs `tools/emulator-smoke.sh` on Android 16 and 17. It takes pictures
of the pages with made-up counts, then taps the emulator's touchscreen and checks the reader's counts: in an ordinary
box, a password box, a PIN box, the home screen and the lock screen. Last, the whole way through the real Shevery with
the release build, also with Pulse closed. The part `basic` turns Basic mode on through Shevery, restarts the emulator, checks that it counts
without anyone opening Pulse, starts Shevery again and then stops it, and checks that no touch is counted twice.
The backup is tested against Firebase's own emulators with the real rules: two made-up devices, all devices together,
and reinstalling and restoring, which must give the same counts.
