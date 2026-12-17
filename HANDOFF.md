# HANDOFF #2 — Phase 4A (HOME feasibility) + Phase 5A (VOID v0.1.0 → v0.2.0)

Date 2026-12-17. Previous: [HANDOFF #1](docs/handoffs/HANDOFF-1.md).
**Stop point reached:** v0.2.0 is built and verified locally and on an emulator. **Nothing was installed on the TV.** No package
state, persistent setting or HOME role was touched. Debloating is deferred indefinitely.

## 1. Milestones

| Version | Commit | Scope |
|---|---|---|
| v0.1.0 | `b0e3bcf` | project setup, app discovery, home layout, dot-matrix wordmark + clock, date, favourites dock, D-pad navigation, launching, Android settings access, safe exit (BACK → stock launcher), basic drawer |
| v0.2.0 | `22a749e` | design tokens, monochrome artwork, focus transitions, context menu, reordering, favourite add/remove, hide/restore, VOID settings, reduced motion, refinement |

## 2. Architecture decisions (details in DECISIONS.md D-004…D-011, ARCHITECTURE.md)

- Kotlin + Android Views. RecyclerView is the **only** runtime library. No Compose, WebView, DI, analytics or networking.
- Layers: `core/` (pure Kotlin, unit-tested) · `data/` (PackageManager, SharedPreferences) · `platform/` (all intents) ·
  `ui/` (home, drawer, menu, settings, tiles, art, design tokens).
- One activity for home, drawer and menu (layers, ViewStub-inflated on first use) plus a non-exported SettingsActivity.
- Nothing polls: the clock updates on the system minute tick, and receivers are registered only while visible.
- App ID `app.voidtv.launcher` (`void` is a Java keyword). minSdk 26, targetSdk 35.
- First install = ordinary leanback app. HOME is a separate, later, approved step.

## 3. Design implementation (DESIGN_SYSTEM.md)

Tokens exactly as briefed (`#080808`, `#111111`, `#1B1B1D`, `#F5F5F5`, `#969696`, accent `#FF3B30`). A dot-matrix
renderer draws the wordmark and clock from an original 5×7 glyph table (no font file). Other text uses the system sans-serif.
Layout is built for 960×540 dp with 48/32/28 dp safe margins. Six 132×80 dp tiles fill the safe width exactly.
Focus: off-white fill, dark artwork, outer ring, 1.06× scale (1.04 subtle), label below. Motion: focus 140 ms, colour
120 ms, drawer 200 ms, menu 150/120 ms, ease-out, interruptible, transform/alpha/colour only. Reduced motion and the system
animator scale make transitions instant. Monochrome artwork is generated on the device from each app's banner or icon,
falling back to the app name in text.

Emulator screenshots: `reports/screens/` (home, settings-focus, drawer, menu, settings, hidden apps, original art).

## 4. Build results (local, 2026-12-17)

| Item | Result |
|---|---|
| `assembleDebug` | OK. `launcher/app/build/outputs/apk/debug/app-debug.apk`, 1.73 MB (debuggable, not minified) |
| `assembleRelease` | OK. `launcher/app/build/outputs/apk/release/app-release-unsigned.apk`, **168,470 B** (R8 + resource shrinking) |
| `lintDebug` (+ lintVital on release) | **No issues found** (each suppression is local and commented) |
| Signing | Release is **unsigned** because no keystore exists yet. For the emulator a copy was signed with the local debug key (scratch only). APKs are git-ignored |
| ABI | No native code, so it runs on the TV's 32-bit ARMv7 userspace |

## 5. Dependencies, permissions and manifest (aapt2 audit of the release APK)

- Runtime: `androidx.recyclerview:recyclerview:1.3.2` → androidx core 1.7.0, collection, customview, lifecycle-runtime 2.3.1
  (transitive), plus the Kotlin stdlib 2.0.21. Test-only: junit 4.13.2, androidx.test runner/core/ext-junit.
- **Permissions: none.** `uses-feature` leanback and touchscreen are both `required=false`.
- Components: `HomeActivity` (exported, MAIN + LEANBACK_LAUNCHER, singleTask) and `SettingsActivity` (not exported).
  No services, receivers, providers or **HOME category**.
- `allowBackup=false` + data-extraction rules that exclude everything. Preferences never leave the TV.

## 6. Tests

| Kind | Result |
|---|---|
| JVM unit (discovery, favourites/ordering, prefs persistence/reset, clock, dot font, mono mask) | **33/33 pass** |
| Instrumented on emulator (D-pad navigation, drawer, focus restore, menu trap, long-press, reorder + persist, recreation) | **9/9 pass** |
| Manual on emulator | launch from dock and drawer + return (focus restored), Home key → stock launcher, BACK exit, hide → restore, artwork toggle, reset, **process death → focus restored**, 30-key burst, no crashes |

Emulator: Android TV 14 (API 34) arm64, `tv_720p` (1280×720, 213 dpi, which matches the TV's UI), 2 GB, software GPU.
See `docs/testing-plan.md` for the exact commands.

## 7. Performance: baseline vs VOID

| Metric | launcherx on TV (measured) | VOID v0.2.0 on emulator (measured) | VOID on TV |
|---|---|---|---|
| PSS idle on home | 79 MiB (+ about 40–47 MiB coreservices) | 26,708 KB (about 26 MiB) | **not measured** |
| Idle CPU | 8.85% | 1 tick (10 ms) in 60 s, about 0.02% | **not measured** |
| Frames during D-pad | p50 21 / p90 28 ms | p50 17 / p90 18 ms (software GPU, not comparable) | **not measured** |
| Cold start | — | 145–149 ms | **not measured** |
| APK | — | 168 KB (target < 10 MB) ✓ | — |

The emulator is 64-bit with 2× the RAM and a different GPU, so its numbers show direction only. *Correction:* the
v0.2.0 commit message says "PSS 26.7 MiB". The measured value is 26,708 KB, about 26.1 MiB.

## 8. Proposed TV install — **needs owner approval** (not executed)

Before installing: choose a signing option.
- **(a) Debug key** (fastest, evaluation only). Moving to a release key later means uninstalling and reinstalling,
  which loses VOID's preferences.
- **(b) Dedicated release key** created on the Mac at `~/.android/void/` (outside the repo, never committed). I'd generate
  it on approval. The owner keeps the password.

Commands (run with the TV transport selected explicitly):

```sh
. scripts/env.sh
scripts/connect.sh check                                   # TV transport; re-enable Wireless debugging if rebooted
cd launcher && ./gradlew assembleRelease                   # then sign per (a) or (b)
adb -s <tv> install -r <signed void-0.2.0.apk>             # ordinary app; no HOME filter, no permissions
adb -s <tv> shell am start -W -n app.voidtv.launcher/.ui.home.HomeActivity
export VOID_TARGET_PKG=app.voidtv.launcher VOID_TARGET_ACTIVITY=app.voidtv.launcher/.ui.home.HomeActivity
scripts/benchmark.sh home-idle 6 10   # brings VOID to front → PSS/CPU comparison
scripts/benchmark.sh jank 3           # D-pad frame stats on VOID (DOWN opens the drawer; pattern differs from launcherx)
```

VOID also appears in the Google TV apps row as "VOID" with its banner. Owner checks: legibility at distance, real
artwork in monochrome, the Inputs button, long-press OK on the TCL remote, BACK returns to Google TV.

## 9. Rollback

`adb -s <tv> uninstall app.voidtv.launcher`, or on the TV: Settings → Apps → VOID → Uninstall. VOID changes no system
state, so uninstalling restores the previous state completely. launcherx stays HOME throughout (RECOVERY.md).

## 10. HOME feasibility findings (docs/launcher-feasibility.md)

- **Verified:** launcherx holds the HOME role (fallback enabled) with two HOME activities at priority 2. A real system chooser
  intent exists (`android.settings.HOME_SETTINGS` → permissioncontroller), as do REQUEST_ROLE and default-apps intents.
  The shell user holds `MANAGE_ROLE_HOLDERS`, `MANAGE_DEFAULT_APPLICATIONS` and `BYPASS_ROLE_QUALIFICATION`. Long-press Home
  opens the notification panel, and double-tap opens PiP. The passthrough input URI resolves only to TCL's browser.
- **Assumed, untested:** a Home press goes to whichever app holds the role; role fallback to launcherx when VOID is
  uninstalled; persistence across reboot and launcherx updates.
- **Recommendation:** after the ordinary-app phase, a HOME-candidate build tested via the system chooser (approval
  needed), with recovery drills before daily use. No shell role forcing, no disabling of launcherx, no key interception.

## 11. Limitations / known gaps

- Monochrome masks are tuned on emulator artwork only. Real YouTube, Netflix, Prime and Spotify banners are untested.
  Poor separation falls back to the app name, or the owner can switch to Original artwork.
- Long-press OK uses Android's long-press timeout. Whether the TCL remote delivers a held OK the same way is unverified.
  MENU works as an alternative where the remote has that key.
- The drawer was tested with 4 apps (emulator). The TV has 20 leanback apps, so scrolling and focus at grid edges need a check.
- HOME-mode code path (BACK stays inside VOID when launched as HOME) exists but isn't exercised in any build.
- TalkBack wasn't tested.
- Strings are English only.

## 12. Remaining hardware verification

All TV metrics in §7. Remote behaviour (held keys, long-press, MENU). Artwork. Inputs button. Overscan at viewing distance.
Behaviour across standby/wake. Memory pressure with streaming apps (onTrimMemory paths).

## 13. Decisions for the owner

1. Approve installing v0.2.0 on the TV as an ordinary app (yes/no), and choose signing (a) debug key or (b) dedicated key.
2. When to start the HOME-candidate investigation (Phase 5C).
3. Open from HANDOFF #1: HDMI-CEC check; visible names of TCL waterfall/guard/suspension (now low priority, since debloating is deferred).

## 14. Addendum — owner-approved TV install (2026-12-17 15:32–15:41)

- Signing: the owner chose a **dedicated release key**. The owner created it in their own terminal
  (`scripts/make-release-key.sh`: PKCS12, RSA 4096, CN=VOID, `~/.android/void/`) and signed with `scripts/sign-release.sh`.
  The password was never seen or stored by Claude. Gradle no longer reads any signing properties. Cert SHA-256 is in RECOVERY.md.
- Installed `void-0.2.0-release.apk` (181,893 B). Before and after: HOME holder = launcherx, 0 disabled packages, /data free 1.1 GiB.
- **Incident:** the install defaulted to all users, so VOID is also installed for secondary user 10 (not running). The fix,
  `pm uninstall --user 10 app.voidtv.launcher`, was offered; the owner chose to leave it for now. Future installs use `--user 0`.
- Functional (verified on TV with `adb input` key events): see docs/testing-plan.md. Inputs opens tvcenter.
- Measured on TV: PSS 51.1 MiB (target < 50, missed by about 1 MiB; 8.1 MiB private dirty, 22.9 MiB private-clean `.so`,
  assumed GPU driver). VOID's idle CPU about 0.07%. Frames p50/p90 **11/12 ms** vs launcherx 21/28. Hot return 132 ms.
  Cold start 1.3–1.5 s.
- Proposed v0.2.1 (not started): (1) reject gradient-like masks → text/icon fallback; (2) app discovery off the main thread
  (226–609 ms today); (3) close the drawer when VOID is left via Home; (4) investigate the `.so` memory (e.g. whether
  software rendering is viable — would need frame re-measurement).

