# ROADMAP

| Phase | Goal | Device changes? | Status |
|---|---|---|---|
| 0 | Mac tooling + Wi-Fi ADB connection | Debugging settings only (by owner) | done |
| 1 | Read-only hardware/OS/memory/package audit | No | done |
| 2 | Repeatable performance baseline | No | done (long standby, playback retention pending) |
| 3A | Read-only package evidence + draft classification | No | done |
| 3B | Debloat | — | **deferred indefinitely** (owner, Phase 4A/5A brief) |
| 4A | HOME feasibility (read-only) | No | done — `docs/launcher-feasibility.md` |
| 5A | VOID v0.1.0 + v0.2.0 built and verified locally/emulator | No | done |
| 5B | Install VOID as an ordinary app, measure on the TV | Install of our APK only — **needs approval** | next |
| 5C | HOME-candidate build, chooser test, recovery drills | Yes — **separate approval** | later |

## Ideas for later (not implemented, each opt-in, each needs its own performance check)

- Ambient / screensaver mode with a large dot-matrix clock (uses the system DreamService. No continuous rendering in VOID).
- Spotify / media "now playing" line using MediaSession (needs notification-listener access, so ask first).
- Weather in the date line (needs network, which conflicts with the zero-network principle. Opt-in only).
- Input switching per HDMI port (needs a verified intent per port; see feasibility §4).
- Per-app custom monochrome artwork overrides for logos the automatic mask handles poorly.
- Dock pages / second row; folders.
- Remote quick actions (sleep timer, picture mode) via intents to TV Settings, if they exist on this firmware.
- Localization of VOID's own strings.
