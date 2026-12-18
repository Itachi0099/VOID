![VOID](docs/preview/void.svg)

# VOID for Android TV

A lightweight launcher for the apps you use and the music you leave on.

![Now Playing with synthetic album art and a matching gradient](docs/preview/playing.png)

**v1.0.0 release candidate** · [Editions](#editions) · [Installation](#installation) · [Measurements](#measurements) · [Changelog](CHANGELOG.md)

VOID opens from the TV’s apps row. Google TV remains the system Home. Choose Standard for the launcher or Music for Spotify integration.

## A quieter Home

VOID opens to a clock and a row of favourites. The drawer keeps the rest of your apps within reach. Choose transparent, soft or solid tiles, change the dock position and decide when labels appear. Hiding an app affects only VOID.

Open **Settings → Hidden apps** to restore a missing tile. The default library includes YouTube, Spotify, Netflix, Prime Video, JioHotstar and Play Store when installed. The gear icon also gives you control over tile size, colour, the clock and date.

With **Cinema Mode** enabled, the dock and controls fade away after a delay. The clock and date stay visible. The first navigation press brings everything back without opening an app.

| Home | Applications |
| --- | --- |
| ![Home with a dot-matrix clock and favourite apps](docs/preview/home.png) | ![Application drawer](docs/preview/drawer.png) |
| **Cinema Mode** | **Aura settings** |
| ![Clock and date in Cinema Mode](docs/preview/cinema.png) | ![Aura settings with preview option](docs/preview/settings.png) |

## Music and light

**Aura** paints light along the edges of VOID’s own screen. Preview a palette, choose Aura, Wave or Minimal, and adjust the intensity. In Music, the colours can follow Spotify album art.

**Now Playing** gives the artwork room to fill the screen with colour. The controls fade after four seconds. A navigation press brings them back. With reduced motion, the composition stays still.

| Aura preview | Now Playing |
| --- | --- |
| ![Warm edge lighting around Home](docs/preview/aura.png) | ![Synthetic track showing album colours and transport controls](docs/preview/controls.png) |

Emulator captures from v0.6.0 (Home and drawer), v0.7.0 (Aura) and v0.8.0 (Cinema and synthetic playback, before STAGE).

[Browse the screenshot gallery](docs/screenshots/) · [Focused tile](docs/screenshots/v0.6.0/2-focused-app.png) · [Appearance settings](docs/screenshots/v0.6.0/7-settings-appearance.png)

## Editions

| | Standard | Music |
| --- | --- | --- |
| Dock, drawer, Cinema and palette previews | Yes | Yes |
| Spotify colours and Now Playing | No | With access |
| Notification listener | Absent | Optional system grant |
| Optional Red shortcut outside VOID | No | With Accessibility access |

### Privacy and permissions

Neither edition requests internet access or includes ads or analytics. Standard requests no permissions and runs no services. Music uses Android’s notification access to discover Spotify’s media session. This is a broad system grant. VOID ignores posted notification contents and processes track metadata and artwork locally. You can revoke access in Android settings.

## Installation

VOID runs as a standalone app. Android and the system Home button stay in place. VOID needs no root access. Colour shortcuts work inside VOID. Music can also use Red in other apps if you opt in.

The milestone targets Android TV 8.0 or newer (API 26+). Physical testing used a TCL 43S5K running Android TV 14. Other firmware may expose different notification access settings.

Use JDK 17, Android SDK Platform 35 and a connected development TV or emulator. Set `JAVA_HOME` and `ANDROID_HOME`. On macOS with Homebrew and the default SDK location, run `. scripts/env.sh` from the repository root. Choose **one** debug install task. If multiple devices are connected, set `ANDROID_SERIAL` to the intended target first.

```sh
cd launcher
./gradlew installStandardDebug
# Or, for Spotify integration
./gradlew installMusicDebug
```

Open VOID from the TV’s apps list. Both editions use `app.voidtv.launcher` and share one install slot. Android requires matching signatures for an in-place update. Uninstalling clears preferences. To leave VOID, press Home. To remove it, use Android Settings → Apps → VOID → Uninstall.

For Music, open **Settings → Aura → Music source**, grant access if desired and start Spotify on the TV. Return to VOID and select the music note while playback is active or paused.

### Remote navigation

| Key | Action |
| --- | --- |
| D-pad and OK | Move focus and select |
| Hold OK or press Menu on an app | Open tile actions, including favourites and hiding |
| Left or Right in Move mode, then OK | Reorder a favourite and finish |
| Back in Now Playing | Return to VOID Home |
| Previous, Play/Pause and Next on screen | Control playback when Spotify offers the action |

### Colour buttons

Open **Settings → Remote buttons** to change any assignment or turn it off. A held button acts once. All four shortcuts were tested on the physical TV.

| Red | Green | Yellow | Blue |
| --- | --- | --- | --- |
| VOID Home | Spotify | Now Playing when available in Music | Cinema Mode |

### Red in other apps

In Music, open **Settings → Remote buttons → Red button in other apps**. Read the [compatibility screen](docs/screenshots/v1.0.0/after-global-red-step.png) before deciding whether to enable the service in Android Accessibility settings. This grant is separate from Spotify access.

Android lets the service filter key events. VOID handles only Red, passes through other keys and cannot retrieve window contents. **Holding a volume button may stop repeating** on some TVs. Turn off VOID’s service in Android Accessibility settings to stop filtering. Assigning Red to Off disables the shortcut but leaves the service running.

## Measurements

On a TCL 43S5K running Android TV 14 with 932 MiB of kernel-visible RAM, Music averaged **15.1 fps** during Now Playing. PSS ranged from 24.1 to 30.1 MiB. In separate 60-second windows, VOID drew one frame while paused and zero frames with Spotify in front.

D-pad navigation missed the 3% jank target during Spotify playback. With the Red service off, 0.32% of frames were janky while paused and 5.9–17.0% during playback. See [measurements and test conditions](docs/PERFORMANCE.md).

The candidate passed 321 unit tests and 150 emulator tests across both editions. Lint passed for both.

## Architecture

Kotlin and Android Views drive the interface. The dot-matrix clock, monochrome tiles and red wordmark accent use a small [design palette](docs/ARCHITECTURE.md#3-design-system-tokens). Aura draws on Canvas. In Music, one shared `PlaybackHub` reads Spotify’s media session for the lighting and player.

`AtmosphereController` manages Cinema and Now Playing. Only an explicitly opened, foreground Now Playing screen with access, genuine Spotify playback and moving visuals can keep the display awake. Pausing releases that request. Android manages sleep.

## Development

Run these tasks from [launcher/](launcher/) to build and test both editions. Instrumented tests require an emulator or development device.

```sh
./gradlew testStandardDebugUnitTest testMusicDebugUnitTest lintStandardDebug lintMusicDebug
./gradlew assembleStandardRelease assembleMusicRelease
./gradlew connectedStandardDebugAndroidTest connectedMusicDebugAndroidTest
```

Unsigned APKs land in `launcher/app/build/outputs/apk/<edition>/release/`. For benchmarks, use [tv-window.sh](scripts/tv-window.sh) on the TV and [bench-atmosphere.sh](scripts/bench-atmosphere.sh) on the emulator.

## Contributing

For bug reports, include the edition, Android version, remote steps and expected behaviour. Use synthetic tracks for screenshots. Leave device identifiers, personal media and raw logs out of issues and pull requests.

## Roadmap

[Open issues](ROADMAP.md) include navigation under playback load and volume-key compatibility.

[Changelog](CHANGELOG.md) · [Architecture and decisions](docs/ARCHITECTURE.md) · [Device recovery](docs/RECOVERY.md) · [Development progress](PROGRESS.md)
