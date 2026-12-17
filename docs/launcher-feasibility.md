# Launcher feasibility (Phase 4A)

Read-only investigation on the TCL 43S5K, 2026-12-17. Raw output stays private in `reports/raw/feas-*/`
(git-ignored). **Nothing was changed on the TV.** No APK was pulled, modified or decompiled, and no DRM component
was inspected. The evidence comes from `dumpsys package`, `dumpsys role`, `cmd role`, `dumpsys window` and
`cmd package query-activities`.

Labels: **verified** = read from the device in this investigation · **assumption** = not yet tested.

## 1. Who is HOME today

| Fact | Status |
|---|---|
| The HOME role holder (user 0) is `com.google.android.apps.tv.launcherx` (Google TV launcher), `fallback_enabled=true` | verified |
| launcherx lives at `/product/priv-app/TVLauncherXPrebuilt`, flagged `PRIVILEGED`, `UPDATED_SYSTEM_APP` (Play-updated, v1.0.1041211748) | verified |
| launcherx declares **two** HOME activities: `.home.HomeActivity` and `.home.VanillaModeHomeActivity` (Google TV "apps only" mode), both at intent-filter **priority 2** | verified |
| launcherx also handles `com.google.android.tv.ads.intent.action.LAUNCH_ATC_MENU` (an ads-related menu) | verified (purpose not investigated) |
| User 10 (secondary) has **no** HOME role holder in `dumpsys role` | verified; not investigated further, by instruction |
| No TCL package declares HOME. The stock launcher does not depend on a TCL launcher | verified |

## 2. How HOME could change (none of these were tried)

| Method | Evidence | Status |
|---|---|---|
| **System chooser**: `android.settings.HOME_SETTINGS` resolves to `com.android.permissioncontroller/.role.ui.HomeSettingsActivity` (priority 2) | resolved with `query-activities` | intent **verified** to exist. Behaviour **untested**; the TV Settings menu has no visible entry for it |
| `android.settings.MANAGE_DEFAULT_APPS_SETTINGS` → permissioncontroller `DefaultAppListActivity` | resolved | verified to exist, untested |
| `android.app.role.action.REQUEST_ROLE` → permissioncontroller `RequestRoleActivity` (an app asks; the user confirms on screen) | resolved | verified to exist, untested |
| `cmd role add-role-holder --user 0 android.app.role.HOME <pkg>`: the shell UID holds `MANAGE_ROLE_HOLDERS`, `MANAGE_DEFAULT_APPLICATIONS` and `BYPASS_ROLE_QUALIFICATION` (granted by role) | `dumpsys package com.android.shell` | permission **verified**. Whether it works, persists across reboot, or survives a launcherx update is **untested**. **Forbidden** until the owner approves |
| Disabling launcherx | n/a | **Excluded**: violates the "never disable the stock launcher before a tested fallback exists" rule |

## 3. Home-button routing

| Fact | Status |
|---|---|
| Window policy: `mUiMode=UI_MODE_TYPE_TELEVISION`, long-press Home opens the notification panel, double-tap Home opens the PiP menu, the Settings key opens the notification panel | verified (`dumpsys window policy`) |
| A short Home press sends the standard HOME intent, which goes to the HOME role holder | **assumption** (AOSP behaviour). Some Google TV builds special-case launcherx; this needs a test once VOID declares HOME (owner approval) |
| VOID does **not** intercept the Home key. No accessibility service, no key remapping | by design (brief) |

## 4. Inputs / live TV

| Fact | Status |
|---|---|
| TV inputs exist: HDMI (HW5, HW6), composite (HW2), tuners | verified (Phase 4A read-only dump) |
| The standard `TvContract` passthrough VIEW intent resolves **only** to `com.tcl.browser/PlayWebVideoActivity`, so it would open a browser, not an HDMI input | verified |
| `com.mediatek.wwtv.tvcenter` handles only channel/program URIs, but has a leanback launch entry | verified |
| **VOID's Inputs button therefore opens tvcenter's leanback launch intent**, falling back to Live Channels or AOSP Live TV, and hides itself if none exists | implemented; effect on the TV **not yet observed** |

## 5. App inventory relevant to VOID

All the key apps have `LEANBACK_LAUNCHER` entries: Settings, Play Store, YouTube, Prime Video, Netflix and Spotify.
20 leanback-launchable apps in total (verified). VOID needs no permissions to list them (manifest `<queries>`).

## 6. Recovery without ADB (if VOID ever becomes HOME)

| Path | Status |
|---|---|
| Uninstalling VOID automatically falls back to launcherx (`fallback_enabled=true`) | assumption based on AOSP role fallback; test before relying on it |
| Settings → Apps → VOID → Uninstall (TV Settings app, reachable via the Settings remote key / notification panel) | assumption; Settings UI path not yet walked |
| Fire the `HOME_SETTINGS` chooser (from VOID's settings in a future build) | intent verified, UI untested |
| `adb uninstall app.voidtv.launcher` | standard; needs Wireless debugging on (reset at every reboot, see RECOVERY.md) |

## 7. Conclusion and recommended order

1. **Now (approval needed to install):** VOID as an ordinary app, opened from the Google TV launcher. This needs no role
   change, and BACK returns to the stock launcher. This is the v0.2.0 build.
2. **Later (separate approval):** a build that adds a `HOME` intent filter, so VOID appears as a candidate. Nothing changes
   until the owner selects it in the system chooser. First test whether the chooser appears, how Home behaves, whether
   the choice survives reboot, and the recovery paths in §6, in that order.
3. **Not planned:** forcing the role from the shell, disabling launcherx, or intercepting keys.

Open questions: Home routing on this Google TV build (§3); persistence of a role change across reboot and launcherx
updates; whether TCL's delayed boot work (around 280 s after boot) resets anything launcher-related.
