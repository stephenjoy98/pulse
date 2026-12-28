# CLAUDE.md — Pulse

Working notes for Claude. Read this first; it keeps decisions from earlier sessions. README.md describes features for
users, docs/ARCHITECTURE.md the code, CHANGELOG.md every release.

## The project

**Pulse**: an Android app that tracks taps, swipes and app use and draws heatmaps, "similar to WhatPulse" (user,
2026-12-22). Same owner and **same rules as heat-map, mycopi, recipes, toolkit and waypoint**. The shared rules are in
app-common (its CLAUDE.md, README.md, docs/CI.md and docs/HAPTICS.md: read them on its latest `main`, as this submodule may be
behind; the newest dated note counts): mockup first, before/after pictures, SemVer, beta/stable CI, wide dialogs, Material Round icons, M3
Expressive motion, app-common haptics and tiles, the shared About page and apps list.

- Owner **@stephenjoy98** (Canada). Repo **`stephenjoy98/pulse`**, public, default branch `main`. GPL-3.0-or-later.
  Commit trailers from the session's system reminder; no model names in commits or code.
- Package `io.github.stephenjoy98.pulse`, single `app` module, APK `pulse-X.Y.Z.apk`. Toolchain as the other apps.
- **Icon: the user's own picture** `docs/design/logo-source.png` (transparent; the second one, 2026-12-23),
  unchanged on #101820;
  `tools/make_launcher_icon.py`.
- Signing: `app/signing/dev.keystore` (pkcs12, alias `dev`, password `pulsedev`), debug and release. SHA-1
  `D0:86:FC:42:E6:D9:3E:EC:F1:B8:F2:0C:24:4F:DA:17:7A:D0:7A:40`.
- **Fast CI and progress in chat (user, 2026-12-24: "Apply the same CI setup to all other apps and all chats in the
  future")**: the workflow follows app-common's `docs/CI.md`: `build` (debug only on branches, release too on main) ‖
  `unit-tests` ‖ the emulator smoke test as a matrix of suites (pages, records, backup, counting, each on Android 16 and 17; `tools/emulator-smoke.sh <apk> <version>
  <out> <suite>`, `all` runs every one) on a cached emulator snapshot → `pictures` merges them onto ci-screenshots-<API>
  (steps.txt has a section per suite); `publish` on main after build + unit-tests. Docs-only pushes skip the emulator,
  a newer push cancels an older branch run, gradle.properties turns on the build and configuration caches. New taps go
  in the suite they belong to. Every progress update in chat starts with a bar of 20 blocks in
  backticks (user, 2026-12-28; it was 16): `▰▰▰▰▰▰▰▰▰▰▰▱▱▱▱▱▱▱▱▱` 57% · about 4 min left (done ~8:31 AM), then a line per step.
  Times are the user's own, America/Vancouver, never UTC (CI: `TZ=America/Vancouver python3 -I
  app-common/tools/ci_progress.py <owner/repo> <branch>`).
- Version only in `gradle.properties` → `appVersion` (currently **0.14.0**), with a CHANGELOG entry.

## Decisions

- **Exact touches through Shevery** (user, 2026-12-22: uses Shevery, a Shizuku fork that stays connected to wireless
  debugging after a reboot). It needs its own permission in the manifest; see docs/ARCHITECTURE.md. Its source was read
  to check this; it isn't in this repo.
- **What is counted (user, 2026-12-22):** totals only, never the order; **one hour is the smallest step**. Keyboard taps
  stay in the heatmap ("you don't have to show the order"), and count which letters were pressed, not the sequence. A
  passage must explain this to people ("How Pulse counts"). The lock screen is left out.
  Approved with the mockup: password boxes not counted at all (a password typed alone in an hour
  would give away its letters), letters added up per day without the app, letters left out of backups unless turned on.
- **Internet (user, 2026-12-22):** Firebase sign-in for backups and in-app updates, like the other apps. Built in 0.3.0;
  README and the Privacy page say what is sent.
- **Several devices (user, 2026-12-22): "an option to switch devices being viewed", for people with Pulse on more than
  one.** **Approved** (2026-12-22). Built in 0.3.0 with Backup, since each device uploads its own counts to the same account (`docs/design/devices-mockup.png`). Keep every device's counts apart: a random device id, a name and a kind (phone, tablet,
  foldable, computer) with them in the backup, never merged when uploaded or restored. Only sums are added up over
  devices; heatmaps are shown per device, as screens differ.
- **Someday (user, 2026-12-22): a Windows app that counts mouse clicks and keys**, seen in the same Pulse. So the backup
  format mustn't assume a touchscreen, the 72 x 156 grid or Android package names.
- **Foldables and tablets, sometime (user, 2026-12-22), in all the apps**; the note is in app-common's CLAUDE.md. For
  Pulse: a foldable has two touchscreens with their own shape, so a heatmap belongs to a screen, not only to a device.
- **Settings in the dock, and an icon instead of the Shevery tile (user, 2026-12-22):**
  `docs/design/dock-and-connection-mockup.png`, **approved**, incl. an amber dot when counting is off. Never a tile for
  the connection: `ui/ConnectionIcon.kt` has the icon and its sheet, which opens by itself once on a new phone.
- **Settings is a tree (user, 2026-12-22): "have the individual settings nested in each section … instead of having the
  user scroll through the entire list".** One short page of sections, each opening its own page, in this order: account
  first as in the Pixel's settings (inside it Backup and Devices), "Look and feel" second, the rest in the middle,
  Updates and About last. `docs/design/settings-mockup.png`, **approved with the
  plain grey icons** (2026-12-22), built in 0.3.0. **Now in app-common**
  (`SettingsTree`, `AccountRow`, `lookTiles`; user, 2026-12-22: "build the settings tree in app-common next"), so every
  app gets the sections in the same order. Every app has used it since 2026-12-23.
- **Records keeps only the bests (user, 2026-12-22): "Only keep the best section and get rid of the rest"**; instead a
  graph of when the screen was on and off, and a separate one for the charger. "Build both and add a toggle" (user,
  2026-12-22): **Overview** as in the Pixel's battery settings (big number, thick bar in pieces, no card, **no dot at the
  end**) and **Detailed** as an ideogram (a card with an outlined capsule with stripes). Mockups:
  `docs/design/screen-and-charger-mockup.png` (Overview) and the same file at commit 6e86f46 (Detailed). Times are kept
  to the minute and left out of the backup unless turned on: proposed twice, the user didn't object.
- **Sharper heatmap (user, 2026-12-22: "make this graph a bit higher resolution"):** since 0.7.0 72 x 156 squares
  instead of 36 x 78. Older databases and backups are converted (`HeatGrid.finer`).
- **Totals, scrolling and reading the graphs, battery (user, 2026-12-22):** "add a section in records to display distance
  travelled, unlocks, screen time by days, weeks, months, years, all time; make the graph scrollable … Ability to scrub
  through the graph to display the time, app opened. Add another graph that displays the battery percentage."
  `docs/design/records-totals-mockup.png`, **approved** with the Insights icon in the dock. Which app was open when is kept
  by the minute, on the phone only unless "Include times and battery" is on.
- **Colours (user, 2026-12-22):** all in `ui/Palette.kt`; `docs/design/colours-mockup.png` (`mock_colours.py`), chosen after
  many sheets: "Use N". The height map (the user's picture) for heatmaps (the keyboard is teal since 0.10.0, the hourly report orange since 0.12.0); "Dont
  use gradients for other graphs, just use a solid color and highlight the highest bar with a different color": bars and
  screen on `#1565C0`, highest `#C62828`; charger and connected dot `#38B000`; off grey; battery the user's gradient
  `#C40000` 0%, `#FF9900` 15%, `#DBD800` 30%, `#14CC00` 100%.
- **Any day, week or month, and teal (user, 2026-12-23), built in 0.10.0:** Overview scrolls too; tapping the date opens a
  calendar; a month view; the keyboard on the Heatmap page (`docs/design/calendar-and-keyboard-mockup.png`). From
  `greys-and-keyboard-mockup.png`: "Use darkest for the graphs and for unused portions make use of the background color of the
  app. Use teal for keyboard", then "slightly increase the brightness of the unused portion": between the background and the
  card. Overview / Detailed is a dropdown under Day, Week, Month, and Overview's graphs are on cards:
  `style-dropdown-mockup.png`, **approved**. Weeks are Monday to Sunday everywhere in Records.
- **Percentages and more keys (user, 2026-12-23):** "show the percentage in XX.X% format rather that the numbers", then "build
  it as 0.11.0 with the extra keys and number keys as well" (`docs/design/percent-and-keys-mockup.png`). In all four spans.
  Each digit is counted although I advised one total for all: the user's choice. Number pads are left out.
- **Orange report (user, 2026-12-23), built in 0.12.0:** "Use a single color gradient like the keyboard", "Add few to many
  bar", then of the six in `docs/design/report-colours-mockup.png` "Use orange and keep these gradients saved": they are
  app-common's `Gradients`. The heatmap of the screen keeps the height map.
- Planned: a Basic mode without Shevery (usage access + accessibility, approximate positions).

## Status

0.1.x were test builds with one throwaway page. **0.1.1 works on the user's Pixel 9 Pro XL, Android 17** (2026-12-22):
taps, swipes, no lost events. Order of the rest, all in 0.x: (1) 0.2.0 hourly counts, Today, Heatmap; (2) Apps, Records,
hourly report; (3) letter counts and "How Pulse counts"; (4) Backup, updates, full Settings, About:
done early, in 0.3.0.
- 0.4.0: Apps, one app's page, Records, apps not counted. **"Busiest hour" instead of the mockup's "Fastest minute"**
  (user, 2026-12-22), since an hour is the smallest step.
- 0.5.0: the hourly report (mockup 9), opened from "Hour by hour" on Today.
- 0.6.0: letter counts, the Keyboard page (opened from a tile on Today; the mockup doesn't say where from), "How Pulse
  counts" (shown once before everything, then Settings, Privacy), and the switches in Counting and Backup. Checked with a
  probe on Android 16 and 17: Gboard names its keys; a one-letter suggestion looks like a key, so wide "keys" are ignored.
- 0.7.0: Records without milestones, with the Screen and Charger graphs; sharper heatmaps. The screen comes from Android's
  history (`Usage`), the charger from the reader, which looks at `dumpsys battery` every 15 s (`ChargerLog`): apps can't
  ask for its history, and the phone wakes when it's plugged in or out.
- 0.8.0: Delete counts in Privacy (user, 2026-12-22: "build Delete counts in Privacy next with the updater section so the app
  can be updated from within the app"). The updater was there since 0.3.0 but had nothing to offer: releases are only made
  from `main`, and nothing had been merged. The emulator test updates the app through
  `tools/fake_releases.py`, and uses that instead of GitHub throughout: a published beta is offered over the pages.
- 0.9.0: Totals, `DayTimeline`, battery, app times. Database version 5; the reader's batches have the battery too.
- 0.10.0: any day, week or month in Records, months, cards, darker greys, teal keyboard also on Heatmap.
- 0.11.0: percentages, Space, Backspace, Shift, Enter, comma, full stop and digits. Key names are English only (`Keys`).
  Newer Gboards (Android 17) put parts inside the keys (an empty text in Space, small digits in Q to P): `KeyPage` drops
  whatever is inside a key. The emulator test notes all key names ("key names" in steps.txt).
- **0.13.0 (user, 2026-12-23)**: no Vibration switch in Look and feel any more ("Remove the vibration buttons"); the buzzing stays and
  follows the phone's touch feedback. The account's page and Backup are app-common's `AccountPage` and `BackupPage`
  (`settings/BackupParts.kt`), mockup there in `docs/design/account-and-backup.png`: change their look there, for every app.
  Winter theme too, with `snowOnFirst` for lists of tiles made here. `Prefs.backupEveryHours` is the backup's frequency.
- 0.13.1 (2026-12-27): app icons in About stay up to date, and Cookbook Recipes is out of the apps list (both in app-common).
- 0.13.2 (2026-12-28): app-common's `AppTextField` and `SearchField`; never a bare `OutlinedTextField`.
- Up to 0.6.0 the user got APKs in chat (0.3.0 and 0.6.0). Since then every merge to `main` publishes a beta, which the app
  offers by itself. No stable release unless the user says so.
- Restore only offers backups of the same model: taking over another phone's id would mix two phones. An app-side test
  against the real Firebase needs a Google account, so sign-in itself is only tested by the user.
- 0.1.0 got stuck at "Starting the touch reader" on the user's phone (2026-12-22). Reproduced on the Android 17
  emulator: `KeyguardManager` can't be made in the reader's process there, and Shevery doesn't report a reader that
  crashes. 0.1.1 asks the window service (now `touch/Surroundings.kt`), gives up after 20 s and puts Shevery's log of the
  start in Copy report. In the reader's process, expect any system manager to fail on 17: wrap and test it there.
- CI runs `tools/emulator-smoke.sh` on Android 16 and 17 with the real Shevery; pictures on the branches
  `ci-screenshots-36` and `ci-screenshots-37.2`. Since 0.11.0 in four parts side by side ("pages", "records", "backup",
  "counting"; user, 2026-12-23: "Why is it taking so long for the build? Can you reduce it?"), without a second try when a check failed.
- **No multi-colour gradients in graphs:** the battery's one made the Android 16 emulator hang and vanish when Records,
  Detailed opened (2026-12-22; 4 of 4 runs, 0 of 4 with the same colours from a picture). `levelBrush` uses a picture. If an
  emulator vanishes twice at the same step, suspect the page, not GitHub.
- Mockups: `docs/design/pulse-1.0-mockup.png` **approved** ("look amazing", 2026-12-22);
  `pulse-1.0-additions-mockup.png` (`mock_additions.py`) **approved** with its three limits (2026-12-22).
- **No 1.0 until the user says the app is complete** (2026-12-22). Build it in 0.x versions.
- Firebase: the user made the project and saved the `GOOGLE_SERVICES_JSON` secret (2026-12-22). CI writes the file and
  `tools/check_firebase.py` checks it (never prints values; the log is public). Rules: `firestore.rules`, which the
  user has published; real Google sign-in works on their phone with 0.3.0 (user, 2026-12-22). `firebase.json` is for the local emulators the test uses.
- **0.14.0 (user, 2026-12-28)**: app-common's snow that piles up, slides, falls and turns with the phone; `UpdateNotes` for an update's
  notes (`notesText` is gone); its haptics by Google's guides (its docs/HAPTICS.md: read it before adding a control): `STEP` along
  a graph, one warning buzz for a row that opens a "can't be undone" question (`SettingRow(feel = Haptic.WARNING)`). The dock is
  app-common's `AppDock`; its own copy here is gone. User: "Shared dock should shrink as we have phones with narrower displays
  too", so its five tabs get narrower than 88 dp. CI has the one check named `emulator` (app-common's docs/CI.md).
