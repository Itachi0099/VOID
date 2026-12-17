# RECOVERY

Every change made to the TV is listed here **before** it is executed, with its exact rollback.

## Current state

Only debugging settings have been changed (by the owner, Phase 0). No packages or system settings modified.
**VOID has not been installed on the TV.** (It has been installed only on a local emulator.)

## Phase 0 changes (user-made, via TV settings)

| Change | Rollback |
|---|---|
| Developer Options unlocked (tap Build 7×) | Settings → System → Developer options → toggle off at top. Harmless if left on. |
| Debugging enabled (USB/Wireless/network) | Developer options → turn off the debugging toggle; "Revoke USB debugging authorizations" removes the Mac's key. |
| Mac paired/authorized | Revoke authorizations as above. On the Mac: `adb disconnect`; `~/.android/adbkey*` is the Mac's identity. |

## Operational notes

- **After every reboot, Wireless debugging is off.** Re-enable: Settings → System → Developer options → Wireless
  debugging → on. Pairing is kept. Then read IP:port on that screen and run `scripts/connect.sh connect <ip:port>`.

## VOID app (proposed — not executed; needs owner approval)

| Change | Command | Rollback |
|---|---|---|
| Install VOID as an ordinary app (no HOME filter, zero permissions) | `adb install -r <void.apk>` | `adb uninstall app.voidtv.launcher`, or on the TV: Settings → Apps → VOID → Uninstall |
| VOID preferences (favourites, hidden, display) | none (stored inside VOID) | VOID settings → Reset, or uninstalling removes them |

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
