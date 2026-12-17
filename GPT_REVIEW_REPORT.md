# GPT_REVIEW_REPORT — VOID

1. **Version / commit:** source **v0.3.0** (this commit; see `git log -1`). TV runs **v0.2.0** (installed 2026-12-17).
   Working tree clean except the untracked `reports/claude-latest-response.md`.
2. **Implementation completion: ~80%.** All v0.1–v0.3 P0 features are implemented. Missing: memory < 50 MiB work,
   per-app artwork overrides, localisation.
3. **Independently verified readiness: ~60%.** v0.2.0 is verified on the TV (functional + benchmarks via adb key events).
   v0.3.0 is verified only on JVM tests and the emulator. HOME alias, chooser and recovery are untested on the TV.
   The physical remote and TalkBack are untested.
4. **Features.** Completed: home, clock, dock, drawer, D-pad nav, launching, context menu, reorder, pin/unpin, hide/restore,
   settings, reduced motion, symbol artwork, async discovery, HOME alias + settings, vendor default-hidden.
   Partial: HOME integration (code done, not exercised), first-open p99 fix (prewarm; unmeasured on TV).
   Blocked: none (TV steps await owner approval). Remaining: §9.
5. **Benchmarks (TV unless noted).**
   | | Stock launcherx | VOID 0.2.0 | VOID 0.3.0 |
   |---|---|---|---|
   | PSS | 79 MiB | 51.1 MiB | not measured |
   | Frames p50/p90/p99 | 21/28/34 ms | 11/12/46 ms | not measured |
   | Return to home | 1136 ms | 132 ms (hot) | not measured |
   | Cold start | — | 1313–1487 ms | emulator 238 ms (not comparable) |
   | Discovery | — | 226–609 ms main thread | background thread (emulator 4–21 ms) |
   | APK | — | 181,893 B signed | 173,874 B unsigned |
6. **HOME integration:** `.HomeAlias` (MAIN/HOME/DEFAULT) ships **disabled**. Enabled only by the owner in VOID
   settings, then chosen in the system chooser (`android.settings.HOME_SETTINGS`, verified to resolve on the TV).
   Recovery without ADB: VOID settings → Home screen → turn off / "Open Google TV home" / chooser; or uninstall VOID
   (role fallback to launcherx assumed, untested). The HOME role on the TV is unchanged (launcherx). User 10 has VOID
   0.2.0 installed (owner: leave it).
7. **APK / build:** `launcher/app/build/outputs/apk/release/app-release-unsigned.apk` 173,874 B; sign with
   `scripts/sign-release.sh` (owner password). Previous working APK: `~/.android/void/void-0.2.0-release.apk`.
   Lint: no issues. Unit 36/36. Instrumented 9/9 (Android TV 14 emulator).
8. **Outstanding bugs (by severity).**
   1. Medium: PSS 51.1 MiB > 50 MiB target (0.2.0, TV); mostly clean `.so` pages (assumed GPU driver).
   2. Medium: Role fallback/persistence after VOID becomes HOME is untested; must be drilled before daily use.
   3. Low: Symbol masks are tuned on emulator icons; TV apps (JioHotstar, Sony LIV, Hoichoi, MX Player, TCL apps) unverified.
   4. Low: Long-press OK on the physical TCL remote is unverified (MENU fallback exists).
   5. Low: Quick panel / TCL Channel package mapping is inferred from labels (`com.tcl.suspension`, `com.tcl.waterfall.overseas`).
9. **Remaining work.**
   - To 80% verified: owner signs + approves the 0.3.0 install (`adb install -r --user 0`); re-run TV functional pass +
     `benchmark.sh home-idle/jank` with VOID targets; screenshot artwork.
   - To 90%: owner-approved HOME drill: enable alias → chooser → select VOID → Home key, reboot persistence → switch back
     → uninstall fallback; remote by hand; memory investigation (e.g. trim/profile).
   - To 100%: TalkBack pass, long standby, artwork overrides for poor masks, docs/HANDOFF #3.
10. **Continuation prompt:**
    > VOID repo /Users/manangulati/Projects/VOID. Read CLAUDE.md, GPT_REVIEW_REPORT.md, PROGRESS.md, `git log -3`.
    > Source v0.3.0 is committed; the TV runs v0.2.0. Leave user 10 untouched. Next: owner signs 0.3.0
    > (`scripts/sign-release.sh`), then with approval `adb install -r --user 0` on the TV, re-run the functional pass and
    > benchmarks (VOID_TARGET_* env), update docs. HOME drill only with explicit approval. Be concise.
