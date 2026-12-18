# Recovery

VOID opens from the apps row. Android handles Home, power and standby. Leave the system launcher enabled.

- Press Home to leave VOID. To stop the app, open Android Settings → Apps → VOID → Force stop.
- If volume keys stop repeating, disable VOID in Android Accessibility settings. On the tested TV, force-stopping VOID also disabled this service. Re-enable it manually only if wanted.
- To turn off a colour shortcut, select Off under VOID Settings → Remote buttons.
- To disconnect Spotify, revoke VOID’s notification access in Android settings. Standard has no listener.
- Both editions use the same package. An in-place update requires a matching signing key and a compatible version code. To retain preferences, use a compatible build with the same or higher version code.
- Uninstalling clears local settings. Reinstall a trusted build and grant notification access again only if you want Music integration.

[Return to installation](../README.md#installation)

## Version compatibility

The signed Standard and Music APKs for v1.0.0 use version code 13. If you installed the separate recovery build with version code 14, keep that build until a compatible update is available. Installing v1.0.0 over it is a downgrade. Removing the recovery build first clears VOID preferences and requires you to grant any optional access again.
