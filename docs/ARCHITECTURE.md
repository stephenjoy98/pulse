# How Pulse is put together

```
app/src/main/
  aidl/…/touch/ITouchReader.aidl   what the app asks of the reader process
  java/io/github/stephenjoy98/pulse/
    PulseApp        starts Prefs, Connection, the 15-minute Collector and the vibration engine
    Connection      Shevery/Shizuku: connected → allowed → reader process started; counting on/off, fetching totals
    touch/          runs in the reader process
      TouchService  the class Shevery starts by name
      TouchReader   finds the touchscreens, reads /dev/input/event*, keeps the totals until they're fetched
      Surroundings  per touch: locked? which app? turned? password box open?
      PasswordBox   finds the box being typed in, in `dumpsys input_method`   (plain Kotlin)
      Touchscreens  parses `getevent -p`                                      (plain Kotlin)
      TouchParser   kernel events → taps, long presses, swipes                (plain Kotlin)
      Bucket        totals of one hour, app and way of holding; Batch, Cells: their bytes (plain Kotlin)
      HeatGrid      36 x 78 squares: a finger's path, smoothing, turning      (plain Kotlin)
    data/
      Counts        the database, and every question the pages ask it
      Collector     moves totals from the reader to Counts
      Usage, Use    screen time, opens, unlocks from Android's usage history; Use does the sums (plain Kotlin)
      Period        Today, This week…; Today: what that page shows
      Prefs, AppNames
    ui/
      MainActivity  the pages of the dock, and refreshing while open
      ConnectionIcon  the icon at the top of every page, and the sheet that says what's needed
      TodayScreen, HeatmapScreen, SettingsScreen, HeatPicture, Parts (dock, cards, numbers), Report
app/src/debug/      ReaderMain runs TouchReader from an ADB shell; FieldsActivity and DemoActivity, for the emulator test
app-common/                        shared theme, tiles, icons, vibration (git submodule)
```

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

## How a touch is counted

When a finger lands, `TouchReader` asks for its `Scene` on a second thread, so the kernel's queue is never kept waiting.
When it lifts, the touch waits for that answer:

- phone locked, or Android won't say: not counted
- password or PIN box open: not counted. Asked for touches in the lower 60% of the upright screen, and for all when it's turned
- can't tell whether it's a password box, or asked more than 0.3 s late: counted without its place
- else added to the totals of (hour, app, turned). Upside down is turned back to upright, ROTATION_270 to ROTATION_90

Shevery needs `com.hamondev.shevery.permission.PRIVILEGED_API` in the manifest: it serves apps that only ask for
Shizuku's permission just when its compatibility stub is installed.

## Android quirks

- The touchscreen's coordinates don't turn with the picture and have their own range, often not the screen's pixels.
- The kernel sends only what changed: a second tap on the same spot has no coordinates.
- On Android 17 some managers (`KeyguardManager`) can't be made in the reader's process, so `Surroundings` calls the
  system services' hidden interfaces, which are open to the shell user.
- Only the box being typed in may count in `dumpsys input_method`: it lists earlier boxes too. The samples in
  `app/src/test/resources/input_method` are from Android 16 and 17 emulators.
- Usage events are kept by Android for some days only and arrive late, so the last two hours are always read again.

## Storage and background jobs

`counts.db` (see `Counts`): `touches` per hour, app and turned, with the grids as (square, count) pairs; `app_use` and
`unlocks` per hour; `meta` for the last batch and how far usage was read. Settings are in the `pulse` preferences.
One WorkManager job, `collect`, every 15 minutes.

## Checks

`./gradlew assembleDebug testDebugUnitTest`. CI also runs `tools/emulator-smoke.sh` on Android 16 and 17. It takes pictures
of the pages with made-up counts, then taps the emulator's touchscreen and checks the reader's counts: in an ordinary
box, a password box, a PIN box, the home screen and the lock screen. Last, the whole way through the real Shevery with
the release build, also with Pulse closed.
