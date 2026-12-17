# RECOVERY

Every change made to the TV is listed here **before** it is executed, with its exact rollback.

## Current state

Only debugging settings have been changed (by the owner, Phase 0). No packages or system settings modified.

## Phase 0 changes (user-made, via TV settings)

| Change | Rollback |
|---|---|
| Developer Options unlocked (tap Build 7×) | Settings → System → Developer options → toggle off at top. Harmless if left on. |
| Debugging enabled (USB/Wireless/network) | Developer options → turn off the debugging toggle; "Revoke USB debugging authorizations" removes the Mac's key. |
| Mac paired/authorized | Revoke authorizations as above. On the Mac: `adb disconnect`; `~/.android/adbkey*` is the Mac's identity. |

## Operational notes

- **After every reboot, Wireless debugging is off.** Re-enable: Settings → System → Developer options → Wireless
  debugging → on. Pairing is kept. Then read IP:port on that screen and run `scripts/connect.sh connect <ip:port>`.

## General emergency procedures

- **A disabled package broke something:** `adb shell pm enable <package>` (works for packages disabled with `pm disable-user`).
- **No ADB but TV usable:** Settings → Apps → See all apps → Show system apps → find the app → Enable.
- **Custom launcher misbehaves:** press Home and pick the stock launcher in the chooser, or
  Settings → Apps → Default apps → Home app (exact path TBD on this firmware), or `adb uninstall <void package>`.
- **Last resort:** factory reset is NOT part of this project's plan and requires owner decision.
