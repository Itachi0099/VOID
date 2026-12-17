# PROGRESS

Legend: `[x]` done and verified · `[~]` in progress · `[ ]` not started

Last verified device state: **unmodified** apart from owner-enabled Developer Options + Wireless debugging.
VOID 0.2.0 is installed as an ordinary app (not HOME).

## Phase 0 — Environment and connection

- [x] Inspect Mac environment (2026-12-17): brew, adb 37.0.3, fastboot, OpenJDK 25.0.2, git present;
      Android SDK / Studio / Gradle / Kotlin absent — not needed for Phase 0–3.
- [x] Create VOID repo, docs skeleton, `.gitignore` excluding private data.
- [x] `scripts/connect.sh` and read-only `scripts/audit.sh`.
- [x] Enable Developer Options on TV (owner, via Settings → System → About → build ×7).
- [x] Debugging options on this firmware: **Wireless debugging** available (Android 11+ TLS pairing).
      Legacy TCP ADB on **port 5555 is also open** (`service.adb.tcp.port=5555`) — not used; see security note.
- [x] Enable Wireless debugging (owner).
- [x] Pair Mac with TV via 6-digit code (`adb pair`) — succeeded 2026-12-17.
- [x] Connect: `adb devices -l` shows `device product:G13_2K_GB model:Smart_TV device:G13`.
- [x] Verify identity: TCL, `ro.oem.key1=ATV00104325S5K` (43" S5K), Google TV (`ro.tcl.product_type=GTV`),
      Android 14 / API 34, build UKN2.241110.001 / AU13, SoC MediaTek MT9221-Lite (mt5867, "t56"), Mali GPU,
      `ro.config.low_ram=true`.
- [x] Verify read-only shell access: `id -u` = 2000 (shell user, not root).
- [x] Stability (measured 2026-12-17): 15/15 `adb shell echo` over 30 s, latency min 44 / median 61 / max 74 ms.
      Forced `adb disconnect`: no auto-reconnect, and the TLS **port changed (33465 → 33215)**; mDNS rediscovery
      in `scripts/lib.sh` reconnects successfully (tested).
      Standby/wake (2026-12-17): ADB auto-recovered on the same port in ~3.6 s.
      Reboot: Wireless debugging is **reset to off at boot**; after owner re-enables it, the new port must be read
      from the TV screen (mDNS connect service not advertised until a manual connect). Pairing persists.

### Security note (decision for owner, no action taken)

Port 5555 legacy ADB accepts TCP connections from any device on the LAN. Connections still require
on-screen RSA approval, but it widens exposure. Option later: turn off when not developing
(Developer options → debugging toggle), or check whether a separate "ADB over network" toggle exists.

## Phase 1 — Read-only system audit

- [x] Run `scripts/audit.sh` (2026-12-17, 41 read-only commands, raw in `reports/raw/20261217-131121/`).
- [x] `docs/hardware-audit.md` — MT9221-Lite, 4×A55 32-bit OS, Mali-G31, 932 MiB, low_ram, UI at 720p.
- [x] `docs/system-audit.md` — HOME role = launcherx (priority 2), 153 pkgs (146 sys / 7 user / 0 disabled).
- [x] Package inventory captured (raw); per-package classification is Phase 3.
- [ ] Explain unknown TCL services (`ttvs`, `waterfall.overseas`, `logkit`, `suspension`) — Phase 3.

## Phase 2 — Performance baseline

- [x] `scripts/benchmark.sh idle` (passive) — run 1: CPU 6.35%, MemAvailable 316 MiB, launcherx 51 + 47.5 MiB PSS.
- [x] `docs/performance-baseline.md` run 2 (owner-approved, active): home idle CPU 8.85% / launcherx 79 MiB;
      frame p50/p90 21/28 ms; cold launch YT 1810 / Spotify 2038 / Netflix 1775 / Prime 2680 ms;
      warm 485 / 317 / 259 / 158 ms; return-home 1136 ms; Spotify↔YouTube both retained 8/8.
- [ ] Retention test with Spotify actively playing (needs owner).
- [x] Standby/wake (short, ~13 s suspend): screen off 0.75 s, screen on 0.02 s, home resumed 0.73 s, ADB back ~3.6 s.
- [x] Reboot: shutdown 8.6 s, first home frame 49.1 s, BOOT_COMPLETED 74.4 s, TCL delayed boot work 280 s after command.
- [x] Post-reboot function check: 6 key apps launch, no crashes; Wi-Fi, BT, remotes OK.
- [x] Owner: playback (Netflix, YouTube) and voice search OK after reboot (manual). HDMI-CEC still unchecked.
- [ ] Long standby (≥10 min) wake test.

## Phase 3A — read-only package evidence (no changes)

- [x] Collect `dumpsys package` for all packages, diskstats, meminfo, running services, boot receivers, visible apps (2026-12-17).
- [x] `scripts/pkg_evidence.py` → per-package evidence table (raw, git-ignored).
- [x] `docs/package-analysis.md` — preliminary RED/YELLOW/GREEN/UNKNOWN draft for review.
- [x] Identified OTA paths: Google (`gms` SystemUpdatePanoActivity) and TCL (`com.tcl.ttvs` versionUpdateApp) → both RED.
- [ ] Owner: identify `tcl.waterfall.overseas`, `tcl.guard`, `tcl.suspension` by their visible names.
- [x] Owner: Netflix + YouTube playback and voice search work normally after the reboot (2026-12-17, manual observation). HDMI-CEC not checked.
- [ ] Decision: reverse engineering (read-only APK analysis) yes/no.

## Phase 4A — HOME feasibility (read-only, 2026-12-17)

- [x] HOME declarations, role holder, chooser/role intents, shell role permissions, Home-key policy, input intents.
- [x] `docs/launcher-feasibility.md` (verified facts vs assumptions). No APK pulled or modified, no DRM inspected.
- [ ] Owner decision: when to test a HOME-candidate build (separate approval).

## Phase 5A — VOID build (local + emulator only)

- [x] Toolchain: JDK 17, SDK cmdline-tools, platform 35, build-tools 35, Gradle wrapper 8.10.2 (D-004).
- [x] v0.1.0 (`b0e3bcf`): home, dot-matrix clock, dock, D-pad, launching, Android settings, safe exit, drawer.
- [x] v0.2.0 (`22a749e`): context menu, reorder, favourites/hidden management, VOID settings, motion polish.
- [x] Verified: 33 unit tests, 9 emulator instrumented tests, lint clean, manifest/permission/dependency audit,
      release APK 168 KB, emulator PSS about 26 MiB, emulator idle CPU about 0%.
- [x] Dedicated release key created by the owner (`scripts/make-release-key.sh`, password owner-only); signed with
      `scripts/sign-release.sh` (2026-12-17).
- [x] Installed on the TV as an ordinary app (owner-approved, 2026-12-17). HOME role unchanged.
- [ ] Accidental user-10 install: **owner chose to leave it for now** (2026-12-17); removal command in RECOVERY.md.
- [x] TV functional check: dock, top controls, drawer (20 apps), launch Netflix, Home → stock launcher, focus restored,
      Inputs → tvcenter, BACK → stock launcher, 0 crashes.
- [x] TV measurements (docs/performance-baseline.md): PSS 51.1 MiB (target < 50 ✗), own idle CPU about 0.07%, frames p50/p90
      11/12 ms, hot return 132 ms, cold start 1.3–1.5 s.
- [ ] v0.2.1 candidates found on the TV: artwork masks of photographic banners (4/20), discovery on the main thread
      (226–609 ms), drawer stays open after leaving via Home, memory just over target.
- [ ] Owner visual check at viewing distance; real app artwork in monochrome.

## v0.3.0 (`5464b3e`, 2026-12-17)

- [x] HOME alias (disabled) + Home screen settings; async discovery + cache; drawer prewarm/reset; symbol artwork;
      new dock defaults + vendor default-hidden. Verified: 36 unit, 9 emulator tests, lint, emulator visual check.
- [x] 0.3.0 signed by owner, installed on TV (`--user 0`, 2026-12-17); screenshots + benchmarks done (GPT_REVIEW_REPORT §5).
- [ ] Physical remote check with owner.
- [ ] HOME chooser + recovery drill on the TV (separate approval).

## v0.4.0 (2026-12-17)

- [x] Debloat audit; 4 GREEN packages disabled for user 0 (owner-approved, RECOVERY.md). VOID 0.4.0 installed on TV.
- [ ] Remote checklist, Settings-without-launcher check, HOME drill (owner at TV).

## Phase-end

- [x] HANDOFF #1 for GPT review (2026-12-17) — now `docs/handoffs/HANDOFF-1.md`.
- [x] `HANDOFF.md` #2 — Phase 4A + 5A (2026-12-17).
