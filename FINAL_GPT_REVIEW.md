# FINAL_GPT_REVIEW — VOID (checkpoint, 2026-12-17)

**State:** TV runs VOID v0.3.0 as an ordinary app. Source v0.4.0 is built and tested but not installed.
HOME is still `launcherx`; the HOME alias is disabled; **no packages disabled**. Phases 3–7 need the owner at the TV.

## Phase 1 — debloat audit (measured, read-only, user 0)
/data free: 1.3 GiB (equal to the baseline). None of the packages below was running (PSS 0).

| Package | App | Partition / flags | Shared UID | App+data | Boot rx | Class |
|---|---|---|---|---|---|---|
| com.mediatek.wwtv.tvcenter | Live TV / inputs | system_ext, sys | android.uid.system | 0.2 MiB | 5 | **RED** (HDMI/inputs) |
| com.mediatek.wwtv.mediaplayer | Media Player | system_ext, sys | android.uid.system | <0.1 | 3 | **RED** (USB playback) |
| com.tcl.guard | Safety Guard | product, sys | android.uid.system | 0.3 | 14 | **YELLOW** (system UID, unknown deps) |
| com.tcl.suspension | Quick Panel | product, sys | android.uid.system | 0.2 | 2 | **YELLOW** (likely remote quick-settings panel) |
| com.tcl.browser | BrowseHere | data, updated sys | none | 34.7 | 0 | **YELLOW** (only handler of TvContract passthrough intent) |
| com.tcl.waterfall.overseas | TCL Channel | data, updated sys | none | 55.6 | 4 | **GREEN** |
| com.google.android.play.games | Play Games | data, updated sys | none | 19.0 | 7 | **GREEN** |
| com.google.android.videos | Play Movies | data, user app | none | 33.6 | 25 | **GREEN** (Google TV store/library feature lost) |
| com.google.android.youtube.tvmusic | YouTube Music | data, updated sys | none | 2.8 | 0 | **GREEN** |
| Hoichoi, Sony LIV, ZEE5, MX Player | — | — | — | — | — | not installed (owner removed) |

`pm disable-user --user 0` stops these packages from running but **frees no storage**. Expected storage recovered:
0 MiB. Expected RAM benefit at idle: about 0, because none of them was resident. The benefit is fewer boot and
broadcast wake-ups. This is estimated, not measured.

Proposed (needs owner approval): disable-user for the 4 GREEN packages only.
Rollback: `pm enable --user 0 <pkg>`, or Settings → Apps → <app> → Enable.

## Phase 2 — VOID decluttering (v0.4.0, verified on JVM and emulator)
- The drawer shows only YouTube, Spotify, Netflix, Prime Video, JioHotstar and Play Store by default.
- Live TV, Media Player, Play Games, Play Movies, YouTube Music, Android Settings and the 4 TCL utilities are hidden
  in VOID only.
- Inputs stay on the home Inputs button. Android Settings stays at the home gear → Android settings.
- Existing users get only the newly hidden packages, added once. Their own choices are kept (unit test).

## Applied 2026-12-17 (owner-approved, verified)
- TV runs **VOID 0.4.0**: owner-signed, installed with `--user 0`, 0 crashes.
  - Measured: cold start 2365 ms on the first launch after the update (includes the first app scan).
  - Observed: VOID's app list shows exactly the 6 target apps.
- Disabled for user 0: Play Games, Play Movies, YouTube Music, TCL Channel. User 10 has 0 packages disabled.
  HOME is still launcherx. Google TV home still loads.
  - Observed: Google TV's "Your apps" still shows TCL Channel and YouTube Music tiles, possibly stale; not tested.
- Observed: VOID shows colour artwork and a 12 h clock. These are saved VOID settings, kept across the update.
