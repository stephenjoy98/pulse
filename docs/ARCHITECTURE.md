# How Pulse is put together

```
app/src/main/
  aidl/…/touch/ITouchReader.aidl   what the app asks of the reader process
  java/io/github/stephenjoy98/pulse/
    PulseApp        starts Connection and the vibration engine
    Connection      Shevery/Shizuku: connected → allowed → reader process started; start, stop, fetch counts
    touch/          runs in the reader process
      TouchService  the class Shevery starts by name; knows whether the phone is locked
      TouchReader   finds the touchscreens, reads /dev/input/event*, keeps the totals
      Touchscreens  parses `getevent -p`            (plain Kotlin)
      TouchParser   kernel events → taps, long presses, swipes (plain Kotlin)
      HeatGrid      36 x 78 counts, and smoothing for drawing (plain Kotlin)
    ui/MainActivity the test page
app/src/debug/…/touch/ReaderMain   runs TouchReader from an ADB shell, for the emulator test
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
4. While the page is open it calls `snapshot()` twice a second.

Shevery needs `com.hamondev.shevery.permission.PRIVILEGED_API` in the manifest: it serves apps that only ask for
Shizuku's permission just when its compatibility stub is installed.

## Android quirks

- The touchscreen's coordinates don't turn with the picture and have their own range, often not the screen's pixels.
- The kernel sends only what changed: a second tap on the same spot has no coordinates.
- `KeyguardManager` tells whether the phone is locked. If it can't, touches are left out rather than risk a PIN.

## Storage and background jobs

None yet: counts live in the reader's memory.

## Checks

`./gradlew assembleDebug testDebugUnitTest`. CI also runs `tools/emulator-smoke.sh` on Android 16
and 17: it taps the emulator's touchscreen and checks the counts, first with the reader alone, then through the real
Shevery with the release build.
