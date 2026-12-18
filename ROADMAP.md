# Roadmap

The [changelog](CHANGELOG.md) tracks completed milestones. The next decision is which commit to ship. The existing local v0.8.0 tag predates two changes tested on the TV.

## Before release

- [ ] Repeat the 60-second paused and playing windows on Music r3. Record frames, process CPU and PSS with the same TV settings as r2.
- [ ] Verify loss and restoration of notification access on physical hardware. Check that leaving Now Playing always restores normal sleep behaviour.
- [ ] Confirm the source revision and release identifier. Preserve the existing tag.
- [ ] Run both editions’ unit, emulator and lint checks on the selected revision. Verify signing, package contents and final file sizes before publishing downloads.

## Rendering work to evaluate

- Coordinate the progress timer with Aura so that independent invalidations do not raise the combined frame rate.
- Measure longer playback with hidden controls before deciding whether to slow the lighting. Keep reduced motion static.
- Keep Canvas as the default unless a controlled TV comparison supports changing it.

## Scope

VOID stays a standalone launcher. System Home replacement, remote remapping, automatic startup and external LED control are outside this milestone.
