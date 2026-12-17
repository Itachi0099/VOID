# Testing plan

Where each kind of result comes from, and what is still owed. Labels: **local** (Mac/JVM), **emulator**
(Android TV 14 AVD), **expected** (reasoned, not observed), **needs hardware** (the TV).

## Commands

```sh
. scripts/env.sh                      # JDK 17 + Android SDK for this shell only
cd launcher
./gradlew testDebugUnitTest           # JVM unit tests
./gradlew lintDebug                   # Android lint (fails the build on errors)
./gradlew assembleDebug assembleRelease
ANDROID_SERIAL=emulator-5554 ./gradlew connectedDebugAndroidTest   # needs the AVD running
```

Emulator: AVD `void_tv_720p` (`system-images;android-34;android-tv;arm64-v8a`, `tv_720p` profile, 1280×720 @ 213 dpi,
2 GB RAM, software GPU). Start it headless with
`emulator -avd void_tv_720p -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect`.

## Automated tests (v0.2.0)

| Suite | Kind | Count | Covers |
|---|---|---|---|
| `AppCatalogTest` | local | 6 | discovery: self excluded, one entry per package, alphabetical, tie-break, blank labels, hidden filter |
| `FavoritesTest` | local | 9 | defaults only if installed, spec order, empty list, hidden/duplicates, add/remove, clamped move, merge, removal not resurrected, hidden keeps place |
| `PreferenceRepositoryTest` | local | 6 | defaults, round-trip of favourites/hidden/settings, corrupt values, revision, reset |
| `ClockTextTest` | local | 4 | 24 h / 12 h, system vs override, every clock string has glyphs |
| `DotMatrixFontTest` | local | 4 | glyph coverage, widths, dots in bounds, unknown characters |
| `MonoMaskTest` | local | 4 | logo on light/dark backgrounds, alpha artwork, rejection of empty/solid art |
| `HomeNavigationTest` | emulator | 5 | start focus, LEFT/RIGHT bounded, UP and back, DOWN→drawer→BACK restores, focus never lost |
| `MenuAndReorderTest` | emulator | 4 | MENU opens menu, focus trapped, BACK restores; long-press OK; move+persist; recreation keeps focus |

Results at v0.2.0: 33/33 local, 9/9 emulator, lint "No issues found".

## Manual emulator checks done (v0.2.0)

Launch from the dock and from the drawer, then return (focus restored) · Home key goes to the stock launcher (VOID
doesn't intercept it) · BACK on home exits to the stock launcher · hide → restore via settings · artwork
toggle · reset (prefs file emptied) · process death while backgrounded (`am kill`) → focus restored on cold
relaunch · 30-key burst lands on the right tile · no crash-buffer entries.

## Audits done

Manifest (aapt2): zero permissions, one exported activity (HomeActivity, LEANBACK_LAUNCHER), SettingsActivity
not exported, no services, receivers or providers, **no HOME category**, `allowBackup=false` plus data-extraction rules
that exclude everything. Dependency tree: `recyclerview:1.3.2` and its AndroidX transitive libraries, plus the Kotlin stdlib.
Nothing networked.

## TV results (v0.2.0, 2026-12-17)

Done on the TV: functional pass (dock, top controls, drawer with 20 apps, launch, Home, focus restore, Inputs → tvcenter,
BACK exit, 0 crashes), PSS, CPU, frames, cold start and hot return (docs/performance-baseline.md). Artwork (18 of 20 apps visible in the
drawer screenshot; 2 not yet seen): 13 clean, JioHotstar fell back to text. BrowseHere, Hoichoi, Quick Panel and Sony LIV became grey gradient blocks (needs fixing).
Screenshots are private in `reports/raw/void-tv-*` (they show the TV's installed apps).

## Still needs hardware

| Check | Why the emulator can't answer it |
|---|---|
| Re-check artwork after the mask fix | photographic banners |
| The physical remote by hand: long-press OK, held keys, MENU key (tests so far used `adb input`) | different input hardware |
| Overscan/legibility at viewing distance on the 43" panel | visual check by the owner |
| Behaviour after standby/wake and reboot (VOID is not HOME, so it should simply be absent until opened) | device power states |
| TalkBack navigation | the AVD has no TalkBack set up |
