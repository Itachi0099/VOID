# RECOVERY

Every change made to the TV is listed here **before** it is executed, with its exact rollback.

## Current state

Only debugging settings have been changed (by the owner, Phase 0). No packages or system settings modified.
**VOID 0.2.0 is installed as an ordinary app** (2026-12-17 15:32). HOME role unchanged (launcherx), 0 disabled packages,
/data free unchanged (1.1 GiB). **Incident:** `adb install` installed VOID for user 0 *and* secondary user 10 (the default
is all users). User 10 is not running. Removing it from user 10 (`adb shell pm uninstall --user 10 app.voidtv.launcher`)
was offered; **owner decided to leave it for now** (2026-12-17). Future installs must use `adb install --user 0`.

## Phase 0 changes (user-made, via TV settings)

| Change | Rollback |
|---|---|
| Developer Options unlocked (tap Build 7×) | Settings → System → Developer options → toggle off at top. Harmless if left on. |
| Debugging enabled (USB/Wireless/network) | Developer options → turn off the debugging toggle; "Revoke USB debugging authorizations" removes the Mac's key. |
| Mac paired/authorized | Revoke authorizations as above. On the Mac: `adb disconnect`; `~/.android/adbkey*` is the Mac's identity. |

## Operational notes

- **After every reboot, Wireless debugging is off.** Re-enable: Settings → System → Developer options → Wireless
  debugging → on. Pairing is kept. Then read IP:port on that screen and run `scripts/connect.sh connect <ip:port>`.

## VOID app (owner approved install as an ordinary app, 2026-12-17; signed with the owner's dedicated release key)

| Change | Command | Rollback |
|---|---|---|
| Install VOID 0.2.0 as an ordinary app (no HOME filter, zero permissions) | `adb -s <tv> install --user 0 launcher/app/build/outputs/apk/release/void-<ver>-release.apk` | `adb uninstall app.voidtv.launcher` (all users), or on the TV: Settings → Apps → VOID → Uninstall |
| VOID preferences (favourites, hidden, display) | none (stored inside VOID) | VOID settings → Reset, or uninstalling removes them |

Signing key: `~/.android/void/void-release.jks`, certificate CN=VOID, SHA-256
`482c4d667f34c70ebbdda15dff25a493e9858117ae1b9fbce8ae6b4dd9c810ef` (outside the repo; password held only by the owner). Losing it means
future VOID updates need an uninstall first (preferences lost); the TV itself is unaffected.

VOID can't change other apps or system settings, so uninstalling it returns the TV to exactly its previous state.
The stock launcher stays HOME throughout. Pressing Home always returns to it.

Future HOME-candidate build (separate approval): recovery paths are listed in `docs/launcher-feasibility.md` §6 and
must be tested before VOID is ever selected as HOME.

## General emergency procedures

- **A disabled package broke something:** `adb shell pm enable <package>` (works for packages disabled with `pm disable-user`).
- **No ADB but TV usable:** Settings → Apps → See all apps → Show system apps → find the app → Enable.
- **VOID misbehaves (current builds):** press Home (goes to the Google TV launcher; VOID is not HOME), then uninstall
  VOID via Settings → Apps, or `adb uninstall app.voidtv.launcher`.
- **If a future build is ever selected as HOME:** uninstall as above (role falls back to launcherx — *to be verified*),
  or open the system chooser `adb shell am start -a android.settings.HOME_SETTINGS` (intent verified to exist, UI untested).
- **Last resort:** factory reset is NOT part of this project's plan and requires owner decision.

## 2026-12-17 — VOID 0.4.0 update + 4 packages disabled for user 0 (owner-approved)
Run: `adb install -r --user 0 void-0.4.0-release.apk`;
`pm disable-user --user 0` com.google.android.play.games, com.google.android.videos,
com.google.android.youtube.tvmusic, com.tcl.waterfall.overseas.
Rollback without ADB: Settings → Apps → See all apps → (Show system apps) → <app> → **Enable**.
Rollback with ADB: `adb shell pm enable --user 0 <pkg>` for each; for VOID, `adb install -r -d --user 0 ~/.android/void/void-0.3.0-release.apk`.
User 10: not touched (the shared APK code updates for every user that has VOID).
