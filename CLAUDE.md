# CLAUDE.md — Pulse

Working notes for Claude. Read this first; it keeps decisions from earlier sessions. README.md describes features for
users, docs/ARCHITECTURE.md the code, CHANGELOG.md every release.

## The project

**Pulse**: an Android app that tracks taps, swipes and app use and draws heatmaps, "similar to WhatPulse" (user,
2026-12-22). Same owner and **same rules as heat-map, mycopi, recipes, toolkit and waypoint** (read heat-map's
CLAUDE.md): mockup first, before/after pictures, SemVer, beta/stable CI, wide dialogs, Material Round icons, M3
Expressive motion, app-common haptics and tiles, the shared About page and apps list.

- Owner **@stephenjoy98** (Canada). Repo **`stephenjoy98/pulse`**, public, default branch `main`. GPL-3.0-or-later.
  Commit trailers from the session's system reminder; no model names in commits or code.
- Package `io.github.stephenjoy98.pulse`, single `app` module, APK `pulse-X.Y.Z.apk`. Toolchain as the other apps.
- **Icon: the user's own picture** `docs/design/logo-source.png` (transparent), unchanged on #101820;
  `tools/make_launcher_icon.py`.
- Signing: `app/signing/dev.keystore` (pkcs12, alias `dev`, password `pulsedev`), debug and release. SHA-1
  `D0:86:FC:42:E6:D9:3E:EC:F1:B8:F2:0C:24:4F:DA:17:7A:D0:7A:40`.
- Version only in `gradle.properties` → `appVersion` (currently **0.1.0**), with a CHANGELOG entry.

## Decisions

- **Exact touches through Shevery** (user, 2026-12-22: uses Shevery, a Shizuku fork that stays connected to wireless
  debugging after a reboot). It needs its own permission in the manifest; see docs/ARCHITECTURE.md. Its source was read
  to check this; it isn't in this repo.
- **Privacy, as promised to the user:** totals per grid square, app and hour only, never the order of taps; the lock
  screen left out; keyboard taps counted without positions (**not done yet**: 0.1.0 counts them in the in-memory
  grid); no internet permission.
- Planned: a Basic mode without Shevery (usage access + accessibility, approximate positions).

## Status

0.1.0 is a test build with one throwaway page, built before any mockup as agreed: it answers whether the reader works
on the user's phones (Pixel 9 Pro XL, S22 Ultra). The emulator test passes. Mockup of the real
app: `docs/design/pulse-1.0-mockup.png` (`mock.py`, `mock.js`), sent 2026-12-22, **not approved yet**. Next: the
copied reports from the phones and the user's word on the mockup. Missing until then: Settings, About, apps list entry, update checks (they need internet, which clashes with
"no internet permission": ask the user).
