# PERFORMANCE

Benchmark method, history across versions, findings and targets. Labels: **M** = measured by script · **O** = manual observation ·
**E** = estimate · **emulator** = measured on the Android TV 14 emulator (relative checks only, not TV timings).

## v1.0.0 candidate on the physical TV

Music on a TCL 43S5K, Android TV 14. Two 60-second Now Playing samples produced 906 and 908 frames (15.1 fps), using 869 and 882 process ticks, about 14.5% of one CPU core. Now Playing PSS ranged from 24.1 to 30.1 MiB. Pausing yielded one frame and three ticks. With Spotify in front VOID recorded zero frames and zero ticks. Playback kept the screen awake for ten minutes.

### D-pad sweeps

| Spotify state | Red service | Janky frames |
| --- | --- | --- |
| Paused | Off | 0.32% |
| Playing | Off | 17.0%, 5.9% |
| Playing | On | 17.8%, 8.4% |
| Playing, Aura disabled | On | 14.3%, 14.7% |

Playback exceeded the 3% navigation target across configurations. The results vary between runs and do not isolate a single cause.

### Emulator checks

In a 15-second idle drawer test, suppressing the covered Home layer reduced frame count from 190 to zero. Synchronising Aura to display refresh brought animation from roughly 12.5 to 15 fps on the emulator.

## v0.8.1 on the physical TV

TCL 43S5K, Android TV 14, 932 MiB kernel-visible RAM. Music edition, 15 fps Aura setting. Each row covers a separate 60-second window measured with `scripts/tv-window.sh`. Ticks measure VOID process CPU time. PSS apportions shared memory.

| Scenario | Frames | VOID ticks | PSS |
| --- | ---: | ---: | ---: |
| v0.8.0 r2 · animated | 1,082 | 1,018 | 29.9 MiB |
| v0.8.1 · animated A | 850 | 800 | 19.6 MiB |
| v0.8.1 · animated B | 850 | 788 | 27.4 MiB |
| v0.8.1 · paused | 1 | 1 | 27.6 MiB |
| v0.8.1 · background with Spotify in front | 0 | 0 | 20.2 MiB |

Synchronising progress and drift with Aura yielded **14.2 fps** in both animated samples at **19.6–27.4 MiB PSS**. The mean of 800 and 788 is 794 ticks, approximately **22% fewer process ticks** than r2 for the same animated scenario. System load varied between runs.

Now Playing stayed awake for 25 minutes of continuous playback without input or a crash. All four configurable in-app shortcuts worked on the TV. Checks included held keys, disabling Green and reassigning Yellow to Cinema.

### Navigation investigation pending

Three Home D-pad sweeps recorded 14.6% janky frames. Frame times at p50, p90, p95 and p99 were 13, 27, 29 and 44 ms. High system load complicates comparisons. Repeat under matched load before attributing a cause.

## Historical measurements and methods
1. Method and scripts · 2. Acceptance targets · 3. Stock baseline (runs 1–3) · 4. VOID history on the TV (0.2.0 → 0.6.0) ·
5. VOID emulator results (0.1/0.2, 0.5.1/0.6.0 A/B) · 6. v0.7.0 emulator results (Aura, lifecycle) · 7. Findings and recommendations ·
8. Not yet measured

## 1. Method and scripts
- `scripts/benchmark.sh <mode>` over ADB (`input keyevent`, `am force-stop`, `am start -W`); modes `idle` (passive), `home-idle [n] [s]`, `jank [runs]`
  (D-pad sweeps, `gfxinfo`), app launch, return-home, `switch`. Override the measured app with
  `VOID_TARGET_PKG=app.voidtv.launcher VOID_TARGET_ACTIVITY=app.voidtv.launcher/.ui.home.HomeActivity`. Output: `reports/raw/bench-*.tsv` (git-ignored).
  Launch times are `am start -W` TotalTime = time to first drawn frame, not time until content is usable.
- `scripts/powerwatch.sh`: passive 1 s ADB/TCP monitor for standby/reboot, with on-device `logcat -b events` as the authority.
- `scripts/bench-aura.sh <scenario>` (v0.7.0; requires `ANDROID_SERIAL`, refuses to run without it; refuses non-emulators unless
  `BENCH_ALLOW_PHYSICAL=1`). Scenarios: `aura-off`, `aura-static`, `aura-animated`, `backgrounded`, `return-after-streaming`
  (`TRIM=BACKGROUND|RUNNING_LOW`, `KILL=1`), `toggle-loop [N]`, `all`. Metrics: PSS (`dumpsys meminfo`), `gfxinfo` percentiles, VOID CPU ticks
  (`/proc/<pid>/stat` utime+stime, 1 tick = 10 ms) over `DUR` s (default 60), pid before/after, Activities/Views counts. Aura prefs are written via
  `run-as` into `shared_prefs/void_prefs.xml` (debug builds only); preview uses `--es void.aura.preview <Name>`. `toggle-loop` cycle: VOID → YouTube → VOID
  (odd cycles deliver a preview via `onNewIntent`; every 4th cycle also finishes the activity with BACK and starts a new instance in the same process).
  Env: `DUR=60 SETTLE=8 PKG STREAM_PKG N=5 SWEEP=1 PALETTE`.
- Emulator: AVD `void_tv_720p` (`system-images;android-34;android-tv;arm64-v8a`, `tv_720p`, 1280×720 @ 213 dpi, 2 GB, software GPU swiftshader),
  headless: `emulator -avd void_tv_720p -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect`. Software GPU overstates CPU
  and frame times; emulator is 64-bit with 2× the RAM.

## 2. Acceptance targets
Foreground PSS < 50 MiB (stretch 30–40); own idle CPU < 5%; frame p50 ≤ 16.67 ms, p90 < 22 ms, p99 ≤ 33 ms; hot return < 500 ms; APK < 10 MB.
v0.6.0 acceptance used PSS ≤ 53.5 MiB and p99 ≤ 34 ms (variance allowance) with unchanged idle CPU. Aura must add **zero** PSS when off and ~0 CPU
when backgrounded.

## 3. Stock baseline (launcherx, unmodified TV)

### Run 1 — passive idle (2026-12-17 13:12, uptime ~25 min)

Command: `scripts/benchmark.sh idle 6 10` (6 samples × 10 s). Foreground: Settings (not the home screen).

| Metric | Median | Range | Type |
|---|---|---|---|
| CPU busy, all 4 cores | **6.35%** | 6.2–6.7% | M |
| MemAvailable | **316 MiB** | 314–324 | M |
| Swap (zram) used | 269 MiB | 269–286 | M |
| launcherx PSS (UI process, backgrounded) | **51.1 MiB** | 48.0–51.3 | M |
| launcherx:coreservices PSS | **47.5 MiB** | 45.8–47.5 | M |
| `/data` free | 1.3 GiB (1,432,828 KiB) | — | M |
| ADB shell round-trip | median 61 ms (44–74, n=15) | — | M |

Caveats: the sampler adds load (`dumpsys` between windows; ~0.4% shell during the window). A home-screen-idle
run is still needed for a like-for-like launcher comparison.

### Run 2 — active, owner-approved (2026-12-17 13:17–13:33)

Method: `scripts/benchmark.sh <mode>` over ADB (`input keyevent`, `am force-stop`, `am start -W`). No persistent changes.
Launch times are `am start -W` **TotalTime = time to first drawn frame** (often a splash screen), not time until content is usable.

#### Home screen idle (launcherx in foreground; `home-idle 6 10`)

| Metric | Median | Range | Type |
|---|---|---|---|
| CPU busy, 4 cores | **8.85%** | 8.5–32.5% (one spike while rows loaded) | M |
| MemAvailable | 283 MiB | 278–303 | M |
| launcherx PSS (foreground) | **79.0 MiB** | 67.5–84.5 | M |
| launcherx:coreservices PSS | 39.6 MiB | 39.6–42.1 | M |

#### Home screen rendering during D-pad sweeps (`jank 3`; 3 rows × 8 right/8 left at 350 ms, n=3 runs, ~990 frames each)

| Metric | Median | Type |
|---|---|---|
| Janky frames (Android's metric) | 0.91% | M |
| Frame time p50 / p90 / p95 / p99 | **21 / 28 / 30 / 34 ms** | M |

p50 above the 16.7 ms budget means the stock home screen renders at roughly 35–48 fps while navigating.
"Janky" stays low because Android 12+ counts only deadline misses that cause a visible stall.

#### App launch (n=5 each; cold = after `am force-stop`, warm = relaunch from Home without stopping)

| App | Cold median (range) | Warm median (range) | Warm state |
|---|---|---|---|
| YouTube | **1810 ms** (1704–2112) | **485 ms** (325–778) | WARM (activity recreated) |
| Spotify | **2038 ms** (1787–3012) | **317 ms** (248–362) | HOT |
| Netflix | **1775 ms** (1585–2110) | **259 ms** (163–477), n=4 — 1 run returned no timing | HOT |
| Prime Video | **2680 ms** (2407–4004) | **158 ms** (127–4053; first warm run was an outlier) | HOT |

The first cold run is consistently the slowest (2.1–4.0 s): page cache and zram state after previous app.

#### Return to home from YouTube (`am start` HOME intent ≈ Home button; n=5)

Median **1136 ms** (1081–1197), launch state HOT (launcherx process already alive). Slow for a resident app —
likely launcherx re-binding rows/content on resume. Key comparison target for VOID.

#### Spotify ↔ YouTube switching (`switch 4`; Spotify idle, not playing)

| Metric | Result |
|---|---|
| Spotify relaunch median | 1152 ms (752–1455), HOT |
| YouTube relaunch median | 1078 ms (824–1925), WARM |
| Other app still alive after each switch | **8/8 yes** |
| MemAvailable during switching | 179–223 MiB |

Relaunching while the other app is resident is 3–4× slower than a warm launch from the home screen (memory pressure;
the outgoing app must be paused/trimmed). Retention with **Spotify actively playing** was not tested.

### Run 3 — standby/wake and one controlled reboot (owner present, 2026-12-17 13:41–13:58)

Tools: `scripts/powerwatch.sh` (passive, 1 s ADB/TCP monitor) + on-device `logcat -b events` timestamps (authoritative).
Standby on this firmware is MStar suspend-to-RAM (`ro.vendor.mstar.str.enable=user_mode`).

#### Standby → wake (n=1, short standby)

| Event | Time | Δ | Type |
|---|---|---|---|
| Ambient mode (`dreamx`) started on its own (idle) | 13:42:22.7 | — | M |
| Power key (standby) | 13:43:01.79 | — | M |
| Screen off (`screen_toggled 0`) | 13:43:02.54 | **0.75 s** | M |
| Power key (wake) | 13:43:24.38 | 22.6 s wall, ~13 s actually suspended (uptimeMillis gap) | M |
| Screen on (`screen_toggled 1`) | 13:43:24.41 | **0.02 s** | M |
| launcherx `HomeActivity` resumed | 13:43:25.12 | **0.73 s** | M |
| Picture visible to owner | — | ~3 s (panel/backlight) | O |
| ADB reachable from Mac | ~13:43:28 | ~3.6 s, **same TLS port, no action needed** | M |

After wake: Wi-Fi enabled; Bluetooth service restarted by the system (new pid) and BT remote `BT_RC833A` reconnected;
Spotify, launcherx, Cast (`mediashell`), Assistant and remote service all retained; MemAvailable 277 MiB (282 before).
**Limitation:** only ~13 s of real suspend. Longer standby (minutes–hours) may behave differently (Wi-Fi/ADB drop).

#### Reboot (`adb reboot`, n=1)

| Milestone | Wall time | From command | Type |
|---|---|---|---|
| `adb reboot` | 13:45:51.98 | 0 | M |
| Kernel start (now − `/proc/uptime`) | 13:46:00.53 | **8.6 s** (shutdown) | M |
| Boot animation start (`sys.bootanim.anim_1`) | 13:46:13.18 | 21.2 s | M |
| Boot animation end ≈ first home frame | 13:46:41.03 | **49.1 s** | M |
| `BOOT_COMPLETED` broadcast | 13:47:06.34 | **74.4 s** (65.8 s after kernel start) | M |
| TCL deferred boot work (`tcl.sys.intent.action.DELAY_BOOT_COMPLETED`) | 13:50:31.66 | 279.7 s | M |

Post-boot: MemAvailable 331 MiB, zram already holding ~285 MiB; launcherx PSS 62 MiB (+35 MiB swapped);


Functional check after reboot (launched via `am start`, 9 s each): YouTube, Spotify, Netflix, Prime Video, Play Store,
Settings → all reached their main activity, process alive, 0 crash-buffer entries. Wi-Fi on, Bluetooth on, BT remote +
IR receiver + TV keypad registered. Owner confirmed Netflix and YouTube playback and voice search work normally (manual observation). **Not verified:** HDMI-CEC.

## 4. VOID history on the TV (ordinary app, owner-signed release builds, Google TV stays HOME)

### VOID 0.2.0 — measured 2026-12-17 15:33–15:41 (release build, owner's key, ordinary app)

| Metric | launcherx baseline (run 2) | VOID target | **VOID on TV (measured)** | Method |
|---|---|---|---|---|
| Foreground PSS | 79 MiB | < 50 MiB (stretch 30–40) | **51.1 MiB** median n=6 (52.4 MiB single breakdown) ✗ by about 1–2 MiB | `benchmark.sh home-idle 6 10`, `dumpsys meminfo` |
| — of which private dirty | — | — | 8.1 MiB | `dumpsys meminfo` |
| — of which code (`.so` clean, private) | — | — | 27.5 MiB code, 22.9 MiB private-clean `.so` | `dumpsys meminfo` |
| System CPU busy, app idle in foreground | 8.85% | — | **6.75%** (median n=6) | `home-idle` (whole TV) |
| VOID's own CPU while idle | — | < 5% | **4 ticks / 60 s ≈ 0.07% of one core** ✓ | `/proc/<pid>/stat` |
| Frame p50 / p90 / p95 / p99 during D-pad | 21 / 28 / — / 34 ms | ≤ 16.67 / < 22 ms | **11 / 12 / 13 / 46 ms** ✓ | `benchmark.sh jank 3` (n=3, ~355 frames each) |
| Janky frames | 0.91% | — | **0.85%** | same |
| Cold start (`am start -W`, after force-stop) | — | — | 2686 (first ever) / 1487 / 1313 ms | n=3 |
| Hot return to VOID (after Home) | return-home 1136 ms | < 500 ms (as HOME) | **111 / 131 / 132 / 134 / 146 ms** ✓ | n=5, `am start -W` |
| App discovery, 20 apps (main thread) | — | — | 609 / 278 / 226 ms | VOID log |
| APK | — | < 10 MB | 181,893 B signed ✓ | `ls` |

Notes:
- The jank pattern differs from launcherx: row 1 is the dock, DOWN opens VOID's drawer and rows 2–3 are drawer rows. Every
  run starts from a fresh launch. The p99 (46 ms) is most likely the drawer's first artwork load (estimated, not profiled).
- The 22.9 MiB of private-clean `.so` pages are file-backed and reclaimable. **Assumption (not verified, no root to
  read smaps):** they are mostly the Mali GPU driver, loaded by any hardware-rendered app, and attributed to VOID because
  it was the only GPU client in the foreground.
- As an ordinary app VOID adds to memory use: launcherx stays resident (73.8 MiB PSS, measured during the VOID run).
  A system-wide saving needs VOID as HOME (separate approval).

### Version comparison (TV, measured unless noted)

| | Stock launcherx | VOID 0.2.0 | VOID 0.3.0 | VOID 0.4.0 | VOID 0.5.1 | **VOID 0.6.0** |
|---|---|---|---|---|---|---|
| PSS (home-idle median, n=6) | 79 MiB | 51.1 MiB | 53.9 MiB (single sample 49.4; private dirty 10.3 vs 8.1) | not re-measured | 52.5 MiB | **42.5 MiB** (42.5–42.6) |
| System CPU, app idle in front | 8.85% | 6.75% | 1.6% | — | 3.05% | 6.65% (whole system; not attributable) |
| VOID own CPU idle | — | 4 ticks/60 s | 1 tick/60 s | — | 1 tick/60 s | 2 ticks/60 s (1 tick = 10 ms; single sample) |
| Frames p50/p90/p95/p99 | 21/28/30/34 ms | 11/12/13/46 ms | 10/11/12/38 ms | not re-measured | 10/10/13/32 ms | **9/10/11/30.5 ms** |
| Janky frames | 0.91% | 0.85% | 0.85% | — | 0.96% | 0.96% |
| Cold start | — | 2686/1487/1313 ms (n=3) | 1347/758/634 ms | 2365 ms (first launch after update, n=1) | 2308 ms first after update; later 623/820/757 ms | — |
| Hot return (n=5) | 1136 ms (return-home) | 111–146 ms | 112–154 ms | — | 80–128 ms | from Settings 74–105 ms; **from YouTube 358–741 ms, then 422–610 ms** |
| Discovery (20 apps) | — | 226–609 ms main thread | 475–903 ms background | — | — | — |
| Signed APK | — | 181,893 B | 190,085 B | — | — | — |

Notes per version:
- **0.3.0** (installed 15:59): one home-idle run was discarded because Google TV, not VOID, was in front. The PSS rise vs 0.2.0 was suspected to be
  the idle drawer prewarm (inflated grid + decoded masks); not profiled, and the 0.6.0 investigation showed prewarm costs only ≈ 0.17–1 MiB.
- **0.4.0** changes only hidden-list defaults, so performance should equal 0.3.0 (estimated); cold start 2365 ms on the first launch after the
  update (includes the first app scan).
- **0.5.1** (installed 2026-12-17 18:48 benchmarks): the artwork disk cache did not measurably change `TotalTime` (first frame, not tile art).
  p99 32 ms met the ≤ 33 ms target for the first time (one 3-run benchmark; variance not characterised). PSS 47.4 MiB was a single sample right
  after the drawer opened and is superseded by 52.5 MiB. System memory available 259 MiB; swap used 413 MiB (whole system). 0 crashes.
- **0.6.0** (installed 21:38–21:58, in-place update, versionCode 7, same certificate; settings kept; 0 crashes). Acceptance (PSS ≤ 53.5 MiB, p99 ≤ 34 ms)
  passed. Jank: run 1 of 3 returned no gfxinfo data (VOID had just been force-stopped); medians are from runs 2 and 3. The PSS drop 52.5 → 42.5 MiB is a
  measured drop but its cause was **not isolated** (whole-system memory similar: 253 MiB available, 410 MiB swap): treat it as one benchmark.
- The 0.2.0 table above also records: private dirty 8.1 MiB; code/private-clean `.so` 22.9 MiB assumed (not verified, no root for smaps) to be the Mali driver.
  As an ordinary app VOID adds to memory use; launcherx stays resident (73.8 MiB PSS measured during the VOID run).

### Return from YouTube investigation (0.6.0, TV)
Return from YouTube was slower than the 0.5.1 baseline (80–128 ms → 358–741 ms). Evidence that VOID's code is **not** the cause:
- From TV Settings, VOID returned in 74–105 ms, the same as the 0.5.1 baseline.
- Emulator A/B, order A,B,A,B, n=8 each (measured on emulator): 0.5.1 median 23 / 43 ms, 0.6.0 median 21.5 / 23 ms from YouTube; no difference beyond noise.
- Code review of the 0.5.1 → 0.6.0 diff: no new work on resume; trim-memory handling unchanged.
- On the TV, YouTube's own pause took ~284 ms and Google TV's home took 984–1338 ms to return from YouTube.
- Once Android killed VOID in the background (oom adj 900) while YouTube was in front, and the return became a process restart (2123 ms).
- Most likely: YouTube's current state on the TV (exit cost and memory pressure) differs from the 0.5.1 run. **Not proven**; a TV A/B would need
  reinstalling 0.5.1, which loses prefs, so it was not done. See also the v0.7.0 findings below.

## 5. VOID emulator results (0.1/0.2, 0.5.1/0.6.0)

### VOID v0.1.0 / v0.2.0 — emulator only (2026-12-17)

**These are not TV measurements.** Android TV 14 emulator, arm64, 2 GB RAM, software GPU (swiftshader), 1280×720 @ 213 dpi.
Release build (R8) signed with the local debug key for the emulator.

| Metric | v0.1.0 | v0.2.0 | Method |
|---|---|---|---|
| Release APK | 149,029 B | 168,470 B (unsigned) | `ls` |
| Cold start to first frame (`am start -W`, n=3) | 153 / 170 / 178 ms | 149 / 149 / 145 ms | after `force-stop` |
| Total PSS, idle on home 10 s after launch | 25,124 KB | 26,708 KB | `dumpsys meminfo` |
| CPU while idle on home | 1 tick / 30 s | 1 tick / 60 s | `/proc/<pid>/stat` utime+stime (1 tick = 10 ms) |
| Frames during 20 D-pad moves | — | 200 frames, p50 17 / p90 18 / p99 20 ms | `gfxinfo` (software GPU: not comparable) |
| App discovery (debug build) | 8 ms for 4 apps | — | VOID log |

### 0.5.1 vs 0.6.0 emulator A/B (measured, same AVD, fresh install, default settings, release builds)

| | 0.5.1 | 0.6.0 |
|---|---|---|
| PSS home idle (5 samples after settle) | 22.1–22.2 MiB | 22.2 MiB |
| Frames, dock navigation (p50/p90/p95/p99) | 17/18/18/18 ms | 17/17/18/18 ms |
| Cold start `TotalTime` (5 runs) | 125–169 ms | 132–161 ms |

Within noise. Extra per-frame work in 0.6.0 (estimated): one 1 dp stroked round rect per unfocused transparent tile; one extra `drawPoints` call for the
clock; in Quiet mode a second bitmap draw only during focus transitions. No new allocations in `onDraw`. Artwork disk cache (0.5.1, emulator): render 12.7–33.9 ms
per tile vs disk load 1.1–1.7 ms; cold start 276 ms (empty cache) → 256 ms (warm); cache 32 KB for 3 tiles. Release APK sizes: 0.5.0 179,826 B, 0.5.1 176,174 B,
0.6.0 185,158 B, 0.7.0 200,502 B (unsigned).

## 6. v0.7.0 emulator results (Aura and lifecycle; measured on emulator, debug/release as noted, no TV)

AVD `void_tv_720p`, API 34, 4 cores, 2 GB, software GPU. **Not TV numbers.**

### Aura (60 s, VOID in front, with the Aura renderer merged)
| Scenario | PSS start → end | CPU ticks (1 = 10 ms) | Frames |
|---|---|---|---|
| Aura off | 41.4 → 35.8 MiB | 2 | 1 |
| Aura static | 42.0 → 36.1 MiB | 1 | — |
| Aura animated (Wave preview) | 42.2 → 36.3 MiB | 191 (software-GPU emulator overstates CPU) | 957 ≈ 16 fps, p50/p99 17/21 ms |

10 on/off cycles: no PSS growth, 1 activity.

### Lifecycle (stub renderer build, before Aura merged; controller path only)
| Scenario | Result |
|---|---|
| aura-off, idle 60 s | PSS 40.5 MiB at start, 35.6 MiB after; CPU 2 ticks / 60 s (single run) |
| aura-off, D-pad sweep 40 s (898 frames) | p50/p90/p95/p99 = 16/17/22/42 ms; 12% janky (software GPU) |
| aura-static / aura-animated (stub renderer) | 1 tick / 30 s each; no change vs off, as expected for a stub |
| backgrounded (behind YouTube) | **0 ticks / 60 s** (also 0 / 30 s with Aura prefs on); pid unchanged |
| return from YouTube, hot (n=8) | median 19 ms (14–52); pid unchanged 8/8 |
| … after `send-trim-memory BACKGROUND` | median 30.5 ms (22–76); pid unchanged; PSS 34.2 MiB |
| … after `send-trim-memory RUNNING_LOW` | median 30 ms (19–65); pid unchanged |
| … after `am kill` (LMK stand-in) | **cold restart 260 ms median (229–394)**; pid changed 8/8 |
| toggle-loop, 20 cycles, one process | PSS 42.6 → 35.7 MiB, steady 34.5–36.7 MiB after cycle 2; Activities = 1; pid constant |

Trimmed and untrimmed hot returns overlap (19 vs 30 ms); no trim-induced re-decode is visible. No leak signal: recreate cycles add ~1 MiB transient that is gone by the next cycle.

## 7. Findings and recommendations (v0.7.0 review, ranked by likely impact)
1. **YouTube return (358–741 ms on TV) is not reproduced by anything in VOID's resume path.** `onStart` only registers the clock receiver; `onResume` calls
   `refresh()` (no-op when prefs revision and app list are unchanged), `aura.onResume()` and `scheduleCinema()`. Emulator hot return ≈ 20 ms. Likely TV cost is outside VOID:
   YouTube's exit, window transition and memory pressure (TV had ~410 MiB swap in use, so VOID's 42 MiB may be paged back in from zram). **Estimated, not proven.** A read-only
   TV check (owner approval): `dumpsys meminfo app.voidtv.launcher` (SWAP PSS) just before the return, and `am start -W` TotalTime/WaitTime split.
2. **Process recreation is the real tail risk.** VOID at oom adj 900 is a cached process behind YouTube, first to be taken by LMK. Emulator cold restart 260 ms; the TV's 2123 ms is ~8×.
   VOID can't prevent it without a foreground service (not allowed: zero permissions). Levers: keep resident size small and cold start lean; Aura must add zero PSS when off.
3. **Drawer open is the p99 frame source.** Framestats during a sweep including DOWN show a burst of ~8 consecutive frames with GPU time 13–46 ms while everything else stays < 2 ms
   (observed on emulator, correlated by sequence, not isolated). `DrawerController` animates `alpha` and `translationY` on a full-screen view holding a RecyclerView without a hardware layer.
   Likely the same cause as the TV's p99 30 ms vs p95 11 ms (estimated).
4. **Trim handling frees little**: `ArtworkCache.onTrimMemory` evicts on BACKGROUND, but bound `TileCardView`s keep their own `Art` reference and a stopped activity keeps its views. The whole art set is
   small (~0.2 MiB mono, ~1 MiB colour), so it doesn't matter and causes no re-decode on return.
5. **Package receiver stays registered while VOID is stopped** (`app.apps.addListener` in `onCreate`, removed in `onDestroy`): every install/update wakes the cached VOID process.
6. **ArtDiskCache clears everything at its 4 MiB cap**: the next cold start re-renders all art. Low risk now (< 1 MiB); matters if Aura adds cached bitmaps.
7. No static references, long-lived handlers or leaked listeners found. Cinema callback removed in `onPause`; clock receiver in `onStop`.

Recommended source changes (not yet made): `DrawerController.open/close`: `.withLayer()` (or `LAYER_TYPE_HARDWARE` during the animation, reset after) and re-measure p99 on the TV (adopt only if p99
improves without PSS cost; proposed benchmark: `jank` extended with 20 drawer open/close cycles, A/B); move `apps.addListener/removeListener` to `onStart/onStop` with `appsDirty = true` in `onStart`; in
`AuraController.trim()`/`onStop` release surface, shaders, bitmaps and provider when Aura isn't drawing so cached VOID stays at the 0.6.0 footprint (≈ 36 MiB emulator); instrument the TV return once
(owner-approved, read-only) before changing anything for finding 1.

### Aura review checklist (performance)
Allocations (nothing in `onDraw`/per-frame callbacks; reuse matrices; `setConfig`/`setPalette` per frame is a no-op) · invalidation (edge band only; static/reduced-motion draws once; one choreographer
callback at ~20 fps) · main thread (palette/bitmap work off-thread; no blocking binder calls in `onResume`/`update()`) · layers (no full-screen software layer or `saveLayer` per frame; no hardware layer left
on) · unbounded caches (palette/bitmap caches bounded in bytes; disk art cache accounted for) · lifecycle (`stop()` on `onPause`, `release()` on `onStop`/`trim()`, animators cancelled, no singleton references to
activity/views) · background (`bench-aura.sh backgrounded` ≈ 0 ticks; no timers, wake locks or media callbacks while stopped) · off means off (no view/provider/callbacks/memory) · toggle (`toggle-loop 40`:
flat PSS, Activities = 1, pid constant). **TV Aura benchmarks (off / static / animated) are still pending** (needs owner-signed install).

## 8. Not yet measured

| Metric | Planned method | Why pending |
|---|---|---|
| v0.7.0 on the TV (Aura off/static/animated PSS, CPU, frames) | `home-idle`, `jank`, `bench-aura.sh` with `BENCH_ALLOW_PHYSICAL=1` | needs owner-signed install |
| Long standby (≥ 10 min) → wake, ADB behaviour | `powerwatch.sh` + owner | needs time |
| Retention while Spotify is playing | `switch` with playback started | needs owner to start music |
| Remote responsiveness | `getevent` timestamps vs. frame present, or manual stopwatch | needs physical remote |
| HDMI-CEC after reboot | manual | not checked |
| Hardware-layer drawer transition A/B | see section 7 | decide after TV numbers |

## v0.7.0 on the TV (measured 2026-12-17 23:24–23:50, signed release build, Aura via the labelled preview extra)
| | v0.6.0 | 0.7.0 Aura off | 0.7.0 Aura animated (Aura style, Tide, 60%, 20 fps) |
|---|---|---|---|
| PSS (15 s after cold start) | 42.5 MiB (home-idle median) | 44.8 MiB | 43.1 MiB |
| Private dirty | — | 7.8 MiB | 10.1 MiB |
| VOID CPU / 60 s | 1–2 ticks | 23–24 ticks (33 frames/min while idle; cause open) | 1067 ticks ≈ 18% of one core |
| System CPU | 6.65% | 8.09% | 11.46% |
| Frames / 60 s idle | — | 33 | 1239 (≈20.6 fps, matches setting) |
| D-pad sweep p50/90/95/99 | 9/10/11/30.5 ms | 10/10/11/17 ms (janky 0.20%) | 14/15/16/22 ms (janky 1.31%) |
- Per-thread during Aura (30 s): RenderThread 453 ticks, UI 63, Mali 62; GPU 8 ms/frame. The full-screen AuraView makes HWUI
  redraw the whole window per Aura frame. Recommended: SurfaceView behind the window (optionally half resolution).
- 10 preview on/off cycles in one process: PSS 50.4 → 50.5 MiB (no growth).
- Behind YouTube: the system killed VOID within 60 s (no background rendering possible).
- Return from YouTube (n=5): 1063 ms (process restart), then 187 / 149 / 81 / 88 ms.
- Owner (observed manually): glow visible; clock and dock readable at 90%; Wave and Aura look good; 15 fps looks fine; D-pad navigation during a preview feels normal.

## v0.7.1 sprint measurements (2026-12-18)

**Renderer A/B** (measured on emulator, software GPU — not representative of Mali). VOID CPU ticks / 60 s, Wave preview, two runs:

| | canvas | surface | surface-half |
|---|---|---|---|
| 15 fps | 245 / 270 | 201 / 78 | 210 / 81 |
| 20 fps | 170 / 136 | 195 / 94 | 217 / 216 |

Run-to-run spread up to 3×: totals are inconclusive. Consistent: UI thread 39–103 → 0–2 ticks with the surface;
RenderThread still busy. PSS ≈ 37 MB in all cases. Visual: surface vs canvas max pixel difference 1/255; half-res 3/255.
Decision: keep canvas until a TV A/B (debug build, owner approval) shows a gain.

**15 vs 20 fps** (measured on emulator, n=3, interleaved): ticks 15 fps 217/566/280 (median 280), 20 fps 217/178/156
(median 178); frames 717–738 vs 979–988 per 60 s (≈12 and ≈16 fps delivered); PSS ≈ 37.2 MB. CPU difference is within
emulator noise. TV evidence remains: 20 fps ≈ 18% of a core (v0.7.0 table above); 15 fps not yet measured on the TV.

**Idle frames, Aura off.** Emulator: 0–1 frames and 0–1 ticks / 60 s in every scenario tried (dock focus, top-row
focus, drawer, preview start/end, app round-trip, 12 h clock). Code review: only `ACTION_TIME_TICK` repaints
periodically (~1 frame/min). TV re-check, VOID in front, 60 s (measured 2026-12-18): 21 frames, 18 ticks
(RenderThread 11, main 4, Mali threads 3), **0** package broadcasts in logcat. The cause is still open; the
package-broadcast hypothesis (AppRepository refreshes) is not supported by this window. Next: framestats cadence on the TV.

## v0.7.1 music edition on the TV (measured 2026-12-18 01:00–01:35, signed release r3, 60 s windows)
Ticks: 10 ms each (600/60 s = one core). PSS swings with low-RAM reclaim; compare CPU/frames, not PSS, across windows.

| Scenario | Frames | VOID ticks | % core | System CPU | PSS / priv. dirty MiB |
|---|---|---|---|---|---|
| Aura off, idle (window includes Cinema fade) | 33 | 23 | 0.4% | 5.3% | 29.5 / 7.6 |
| Aura off, faded (150 s window) | 34 / 150 s | 22 / 150 s | 0.2% | 1.8% | 24.7 / 5.4 |
| Wave preview 15 fps | 932 | 856 | 14.3% | 8.9% | 20.2 / 7.1 |
| Wave preview 20 fps | 1231 | 1113 | 18.6% | 10.7% | 28.1 / 7.5 |
| Live Spotify 15 fps | 909 | 853 | 14.2% | 30.1% (incl. Spotify) | 30.6 / 6.2 |
| Live Spotify, 3 track changes | 938 | 892 | 14.9% | 24.1% | 15.6 / 5.3 |

- 15 fps costs 23% less CPU than 20 fps (~0.9 ticks/frame either way); RenderThread ≈ 72% of VOID CPU when animating.
- **Idle frames resolved:** frame timing shows 1 frame per clock minute plus one 32-frame / 0.55 s burst = the 600 ms
  Cinema fade-out. v0.7.0's "33 frames/min" was that burst. No continuous redraw.
- D-pad sweep (3 runs): p50/90/95/99 = 9/10/11/36 ms, janky 0.64%.
- Background: 0 frames with YouTube or Netflix in front (2 and 25 ticks / 30 s).
- Tool: `scripts/tv-window.sh <label> [secs]` (read-only; frame times, per-thread ticks, PSS, system CPU).

## v0.8.0 on the TV (measured 2026-12-18, signed music release, owner-approved installs, 60 s windows, `scripts/tv-window.sh`)
| Build / scenario | Frames | VOID ticks | VOID CPU (one core) | System CPU | PSS / private dirty |
|---|---|---|---|---|---|
| r2 Now Playing playing (STAGE Aura) | 1082 (~18 fps) | 1018 (RenderThread 767) | ~17% | 19.4% | 29.9 / 11.2 MiB |
| r2 Now Playing paused | 1086 | 964 | ~16% | 14.1% | 29.4 / 8.8 MiB |
| **r3 Now Playing paused** (still frame) | **1** | **1** | **~0%** | **7.4%** | **18.7 / 7.0 MiB** |

- Paused-animation issue **resolved in r3**: paused / stopped playback shows the last Aura frame as a still image; no
  frames, no ticker drift (frames 1086 → 1, ticks 964 → 1).
- Screen-on behaviour (measured, read-only dumpsys every 10 s): while genuinely playing in Now Playing the screen stayed
  on through 11 min without input; after pause the flag cleared within one sample; Ambient Mode followed 10 min and
  sleep 20 min after the pause (the TV's idle timer restarts when the flag is released). Native timers preserved.
- Resolved in v0.8.1. In v0.8.0, the 4 Hz progress tick is not aligned with Aura frames, so playing renders
  ~18 fps instead of 15. Synchronising progress updates with Aura frames should bring it back to ~15 fps.

## v0.8.0 Atmosphere (measured on emulator, software GPU — compare scenarios only)
| Scenario (60 s) | VOID ticks | Frames | PSS |
|---|---|---|---|
| Home idle | 3 | 1 | 33.8 MiB |
| Now Playing animating (synthetic) | 394 | 939 (≈15.6 fps) | 31.6 MiB |
| Now Playing reduced motion | 25 | 61 | 31.1 MiB |

Enter/exit Now Playing ×10 in one process: PSS 38.4 → 27.9 MiB (no growth), FLAG_KEEP_SCREEN_ON absent after every
exit. Tool: `scripts/bench-atmosphere.sh` (emulator only unless `BENCH_ALLOW_PHYSICAL=1`).
