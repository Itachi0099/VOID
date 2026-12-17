# DECISIONS

## D-001 — Use Homebrew's existing adb, defer the full Android SDK (2026-12-17) — *superseded by D-004*

**Context:** Phase 0–3 need only `adb`. adb 37.0.3 is already installed via Homebrew.
**Decision:** No SDK / Android Studio / Gradle install until Phase 4 (launcher PoC).
**Consequence:** Phase 4 will need a JDK supported by the Android Gradle Plugin (likely 17 or 21;
the installed JDK 25 may be unsupported) plus SDK command-line tools.

## D-002 — Raw dumps never committed (2026-12-17)

**Context:** `getprop`, `dumpsys` and package lists contain serials, MACs, account names and IPs.
**Decision:** Raw output lives in `reports/raw/` (git-ignored); only hand-redacted summaries go into `docs/`.

## D-003 — Reversible disabling only (2026-12-17)

**Decision:** Package changes (Phase 3) use `pm disable-user --user 0`, never `pm uninstall`
(even `--user 0`), so `pm enable` always restores. Storage gains are only claimed when `df` shows them.

## D-004 — Android toolchain, installed per user, no global config (2026-12-17)

**Decision:** JDK 17 (`brew openjdk@17`, keg-only, not linked), Android cmdline-tools + SDK in
`~/Library/Android/sdk` (platform 35, build-tools 35.0.0, emulator, one Android TV 14 image). Gradle runs via the
checked-in wrapper (8.10.2, SHA-256 pinned). `scripts/env.sh` sets JAVA_HOME/ANDROID_HOME for one shell only.
No Android Studio. **Why:** AGP 8.7 needs JDK 17+, and JDK 25 is newer than this AGP supports.
**Note:** the wrapper download timed out through Java on this Mac (curl worked), so the distribution was fetched with
curl, checked against Gradle's published SHA-256, and placed in the wrapper cache. The build itself is unchanged.

## D-005 — Kotlin + Android Views + RecyclerView; no Compose (2026-12-17)

**Context:** a 32-bit, 932 MiB, `low_ram` device; the stock launcher uses about 79 MiB PSS.
**Decision:** Views and a single RecyclerView dependency. Compose would add runtime and APK weight, plus JIT warm-up cost
on a 4×A55, for no benefit on a screen this small. Result: the release APK is 168 KB.

## D-006 — Application ID `app.voidtv.launcher` (2026-12-17)

`void` is a Java keyword, so it can't be a package segment. The ID is independent of any domain the owner may later use.

## D-007 — Dot matrix drawn in code, not a font (2026-12-17)

Original 5×7 glyph table plus one `drawPoints` call per view: no font file, licence or download, and it is resolution
independent. Body text uses the system sans-serif.

## D-008 — First install is an ordinary app; HOME is a separate step (2026-12-17)

v0.x declares only `LEANBACK_LAUNCHER`. The HOME role, the system chooser and recovery drills come later, each with
owner approval (see `docs/launcher-feasibility.md`). The physical Home key is never intercepted.

## D-009 — Inputs button opens the TV app, not a passthrough URI (2026-12-17)

**Evidence:** on this TV the `TvContract` passthrough VIEW intent resolves only to TCL's browser.
**Decision:** open the TV-input app's leanback launch intent (tvcenter → Live Channels → AOSP), and hide the button if none.

## D-010 — "Hide" is a VOID preference only (2026-12-17)

Hiding removes an app from VOID's dock/drawer. It never calls `pm` and never disables or uninstalls. Restored in
VOID settings → Hidden apps. Reset clears only `void_prefs`.

## D-011 — Debloat deferred indefinitely (2026-12-17, owner)

The Phase 3A classification stays a draft. No package state changes are planned. The protected list includes
com.tcl.ttvs, com.tcl.partnercustomizer, Google Assistant and anything for OTA, DRM, streaming, BT, Wi-Fi, HDMI, Cast or the remote.
