# VOID

VOID is a lightweight, ad-free Android TV launcher written in Kotlin. Pin your favourite apps to the dock, hide clutter and navigate everything with a TV remote. The launcher works offline and requires no root access.

![VOID home screen on the Android TV emulator in v0.1](reports/screens/v0.1-home-emulator.png)

## Using VOID

Version **0.4.0** was tested on a TCL 43S5K running Android TV 14. VOID supports Android 8.0 (API 26) and later.

- **Open an app** with the D-pad and OK. Hold OK or press Menu on a tile to move it, change favourites, hide it or view app info.
- **Reorder the dock** by choosing Move, pressing Left or Right, then pressing OK to finish.
- **Find a missing app** under VOID settings → Hidden apps. The default library shows YouTube, Spotify, Netflix, Prime Video, JioHotstar and Play Store when installed. Hiding an app in VOID leaves it installed and enabled.
- **Customise the display** from the gear icon. Choose monochrome or original artwork, adjust the clock and date, or reduce motion.

| Tile menu | Settings |
| --- | --- |
| ![Tile actions in v0.2](reports/screens/v0.2-menu-emulator.png) | ![VOID settings in v0.2](reports/screens/v0.2-settings-emulator.png) |

## Build and try it

Install JDK 17 and Android SDK Platform 35. Set JAVA_HOME and ANDROID_HOME for your machine. On macOS with Homebrew and the default Android Studio SDK location, you can source `scripts/env.sh` from the repository root.

```sh
cd launcher
./gradlew testDebugUnitTest lintDebug assembleDebug
```

With an Android TV emulator running or a TV connected through ADB, install the debug build from the same directory.

```sh
./gradlew installDebug
```

Open VOID from your apps to try it first. To offer it as a Home app, go to **VOID settings → Home screen**. This option is off by default. The available Home choices depend on your TV firmware.

For a release build, run `./gradlew assembleRelease`. The unsigned APK is under `app/build/outputs/apk/release/`.

## Project notes

The Android project lives in [launcher/](launcher/). Device audit scripts are separate from the app and are optional. See [Recovery](RECOVERY.md) for rollback steps.

[Changelog](CHANGELOG.md) · [Architecture](ARCHITECTURE.md) · [Design system](DESIGN_SYSTEM.md) · [Roadmap](ROADMAP.md)
