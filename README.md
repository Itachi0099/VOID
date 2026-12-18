![VOID](docs/preview/void.svg)

# VOID for Android TV

A lightweight launcher for the apps you use and the music you leave on.

![Now Playing with synthetic album art and a matching gradient](docs/preview/playing.png)

**v0.8.0 development preview** · [Editions](#editions) · [Installation](#installation) · [Measurements](#measurements) · [Changelog](CHANGELOG.md)

This branch previews local development. Its application source is still v0.4.0. The screenshots, edition names and build tasks below describe the newer milestone. No v0.8.0 download is available here.

## A quieter Home

VOID opens to a clock and a row of favourites. The drawer keeps the rest of your apps within reach. Choose transparent, soft or solid tiles, change the dock position and decide when labels appear. Hiding an app affects only VOID.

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

## Editions

| | Standard | Music |
| --- | --- | --- |
| Dock, drawer, Cinema and palette previews | Yes | Yes |
| Spotify colours and Now Playing | No | With access |
| Notification listener | Absent | Optional system grant |
| Unsigned APK at the v0.8.0 checkpoint | 198,498 bytes | 224,274 bytes |

### Privacy and permissions

Neither edition requests internet access or includes ads or analytics. Standard has no notification listener. Music uses Android’s notification access to discover Spotify’s media session. This is a broad system grant. VOID ignores posted notification contents and processes track metadata and artwork locally. You can revoke access in Android settings.

## Installation

VOID runs as a standalone app. Android and the system Home button stay in place. No root, automatic startup or remote remapping is required.

The milestone targets Android TV 8.0 or newer (API 26+). Physical testing used a TCL 43S5K running Android TV 14. Other firmware may expose different notification access settings.

Once the milestone source is published, use JDK 17, Android SDK Platform 35 and a connected development TV or emulator. From the repository root, choose **one** debug install task.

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

## Measurements

### Physical TV · TCL 43S5K · Android TV 14 · 932 MiB kernel-visible RAM
Music r2 with STAGE Aura, measured over separate 60-second windows. CPU is VOID’s share of one core. PSS counts shared memory proportionally.

| Now Playing | Frames | CPU | PSS |
| --- | ---: | ---: | ---: |
| Playing | 1,082 | ~17% | 29.9 MiB |
| Paused | 1,086 | ~16% | 29.4 MiB |

Aura was set to **15 fps**. The screen rendered about **18 fps** overall because progress updates ran independently at 4 Hz. In r2 the animation continued while paused. The installed r3 fix holds the last glow and stops drift. A repeat TV measurement is pending.

### Emulator · software GPU
At the earlier checkpoint, synthetic animated playback produced 939 frames in 60 seconds and used 31.6 MiB PSS. These results describe a different device and build.

### Automated checks
At the tag, 378 tests passed across both editions. Standard passed 137 unit and 37 emulator tests. Music passed 138 unit and 66 emulator tests. Lint passed for both. These counts and APK sizes predate the trial refinements.

## Architecture

Kotlin and Android Views drive the interface. The dot-matrix clock, monochrome tiles and red wordmark accent use a small [design palette](DESIGN_SYSTEM.md). Aura draws on Canvas. In Music, one shared `PlaybackHub` reads Spotify’s media session for the lighting and player.

`AtmosphereController` manages Cinema and Now Playing. Only an explicitly opened, foreground Now Playing screen with access, genuine Spotify playback and moving visuals can keep the display awake. Pausing releases that request. Android manages sleep.

## Development

With the milestone source, run these tasks from [launcher/](launcher/) to build and test both editions. Instrumented tests require an emulator or development device.

```sh
./gradlew testStandardDebugUnitTest testMusicDebugUnitTest lintStandardDebug lintMusicDebug
./gradlew assembleStandardRelease assembleMusicRelease
./gradlew connectedStandardDebugAndroidTest connectedMusicDebugAndroidTest
```

For bug reports, include the edition, Android version, remote steps and expected behaviour. Use synthetic tracks for screenshots. Leave device identifiers, personal media and raw logs out of issues and pull requests.

[Roadmap](ROADMAP.md) · [Milestone notes](CHANGELOG.md) · [Earlier architecture](ARCHITECTURE.md) · [Decision history](DECISIONS.md) · [Device recovery history](RECOVERY.md)
