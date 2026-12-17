# GPT_REVIEW_REPORT — VOID

1. **Version / commit:** source v0.3.0 (`5464b3e`); **TV runs v0.3.0** since 2026-12-17 15:59 (owner-approved,
   `adb install -r --user 0`, owner-signed, same cert as 0.2.0). Previous APKs kept in `~/.android/void/`.
2. **Implementation completion: ~80%** (accepted checkpoint; no feature work since).
3. **Independently verified readiness: ~70%.** v0.3.0 is verified on the TV: install, dock/declutter, artwork screenshots,
   benchmarks, 0 crashes. Pending: physical remote by hand, HOME drill (not started; recovery without ADB untested = blocker
   for permanent HOME replacement), TalkBack.
4. **Features.** Completed and TV-verified: home, clock, dock (new defaults), drawer, launching, async discovery,
   symbol artwork, vendor default-hidden (4 TCL utilities gone from VOID; packages untouched).
   Implemented, not TV-verified: context menu/reorder/hide by remote, settings pages, HOME alias (kept disabled).
   Blocked: permanent HOME until recovery without ADB is drilled.
5. **Benchmarks (TV).**
   | | Stock launcherx | VOID 0.2.0 | VOID 0.3.0 |
   |---|---|---|---|
   | PSS (home-idle median) | 79 MiB | 51.1 MiB | **53.9 MiB** (single sample 49.4; private dirty 10.3 MiB vs 8.1) — regression |
   | System CPU, app idle in front | 8.85% | 6.75% | **1.6%** |
   | VOID own CPU idle | — | 4 ticks/60 s | **1 tick/60 s** |
   | Frames p50/p90/p95/p99 | 21/28/–/34 ms | 11/12/13/46 ms | **10/11/12/38 ms** |
   | Janky frames | 0.91% | 0.85% | 0.85% |
   | Cold start (n=3) | — | 2686/1487/1313 ms | **1347/758/634 ms** |
   | Hot return (n=5) | 1136 ms (return-home) | 111–146 ms | **112–154 ms** (same) |
   | Discovery (20 apps) | — | 226–609 ms main thread | 475–903 ms **background** thread |
   | Signed APK | — | 181,893 B | 190,085 B |
   Note: one home-idle run was discarded because Google TV, not VOID, was in front. The PSS rise is likely the idle
   drawer prewarm (inflated grid + decoded masks); not profiled.
6. **HOME integration:** `.HomeAlias` (MAIN/HOME/DEFAULT) ships **disabled**. Enabled only by the owner in VOID
   settings, then chosen in the system chooser (`android.settings.HOME_SETTINGS`, verified to resolve on the TV).
   Recovery without ADB: VOID settings → Home screen → turn off / "Open Google TV home" / chooser; or uninstall VOID
   (role fallback to launcherx assumed, untested). The HOME role on the TV is unchanged (launcherx). User 10 has VOID
   0.2.0 installed (owner: leave it).
7. **APK / build:** `launcher/app/build/outputs/apk/release/app-release-unsigned.apk` 173,874 B; sign with
   `scripts/sign-release.sh` (owner password). Previous working APK: `~/.android/void/void-0.2.0-release.apk`.
   Lint: no issues. Unit 36/36. Instrumented 9/9 (Android TV 14 emulator).
8. **Outstanding bugs (by severity).**
   1. High (release blocker for permanent HOME only): recovery without ADB untested (alias off; chooser/fallback undrilled).
   2. Medium: PSS 53.9 MiB > 50 MiB target; +2.8 MiB vs 0.2.0 (likely prewarm).
   3. Low: artwork imperfect for Hoichoi (gradient wedge remains), Play Movies, Media Player; Sony LIV → monogram.
   4. Low: physical-remote long-press OK unverified (pending owner test).
   5. Low: screensaver can take over during unattended tests (procedural, not a VOID bug).
9. **Remaining work.**
   - To 80% verified: physical-remote checklist with the owner (pending).
   - To 90%: owner-approved HOME drill: enable alias → chooser → select VOID → Home key, reboot persistence → switch back
     → uninstall fallback; remote by hand; memory investigation (e.g. trim/profile).
   - To 100%: TalkBack pass, long standby, artwork overrides for poor masks, docs/HANDOFF #3.
10. **Continuation prompt:**
    > VOID repo /Users/manangulati/Projects/VOID. Read CLAUDE.md, GPT_REVIEW_REPORT.md, PROGRESS.md, `git log -3`.
    > TV runs v0.3.0 (verified + benchmarked). Leave user 10 untouched; keep HOME alias disabled; no feature work unless
    > asked. Next: record the owner's physical-remote results; then, only with explicit approval, the HOME/recovery drill
    > (docs/launcher-feasibility.md §6). Be concise.
