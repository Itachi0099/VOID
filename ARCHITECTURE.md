# ARCHITECTURE

VOID is a single-module Android app (`launcher/app`, package `app.voidtv.launcher`) written in Kotlin with Android
Views. Its one runtime library is RecyclerView. It has no services, no receivers in the manifest, no network, no DI framework,
no Compose and no WebView.

```
app.voidtv.launcher
├── VoidApp                 process singletons (lazy): prefs, apps, artwork; forwards onTrimMemory
├── core/                   pure Kotlin, JVM-unit-tested, no Android imports
│   ├── AppEntry, AppCatalog    de-duplicate, sort (Collator), filter hidden
│   ├── Favorites               defaults, displayed list, add/remove/move/merge
│   ├── VoidSettings            settings model + PreferenceRepository over a KeyValueStore
│   ├── ClockText               12/24 h formatting
│   ├── DotMatrixFont           5×7 glyph data
│   └── MonoMask                logo/background separation → alpha mask
├── data/                   Android-backed implementations
│   ├── AppRepository           LEANBACK_LAUNCHER query, cache, package broadcasts (registered only while observed)
│   └── SharedPrefsStore        SharedPreferences "void_prefs" (apply(), backup excluded)
├── platform/Platform       every outgoing intent: launch app, Android settings, app info, inputs
└── ui/
    ├── design/Tokens           colours, motion policy
    ├── dot/DotMatrixView       dot-matrix text view
    ├── icons/LineIconView      gear / input / grid line icons, focus disc
    ├── art/ArtworkCache        single background thread, LruCache (3 MB low-RAM / 8 MB), in-flight de-dup
    ├── tile/                   TileCardView (drawing), FocusAnimator, TileAdapter/TileHolder (dock + drawer)
    ├── home/                   HomeActivity (screen + key routing), ClockController
    ├── drawer/DrawerController all-apps grid layer (ViewStub, inflated on first use)
    ├── menu/MenuController     modal context menu layer (ViewStub)
    └── settings/               SettingsActivity (page stack), RowAdapter
```

## Runtime behaviour

- **One activity for the main experience.** The drawer and menu are layers in HomeActivity, so opening them starts no
  activity. Settings is a separate, non-exported activity.
- **Nothing polls.** The clock re-renders on `ACTION_TIME_TICK` (once a minute) and on time, zone or locale changes.
  Those receivers are registered only between onStart and onStop. The package receiver is registered only while a
  screen is observing. Preferences are re-read on resume only when `revision` changed.
- **Artwork** is decoded off the main thread at tile size and cached as `ALPHA_8` masks (1 byte per pixel), or ARGB for
  Original. The cache drops to a quarter when the UI is hidden and empties on `TRIM_MEMORY_BACKGROUND`.
- **Focus state** (dock index, drawer open + index) is saved in `onSaveInstanceState`, so it survives process death.
- **Key routing** (`HomeActivity.dispatchKeyEvent`), in priority order: BACK (menu → move mode → drawer → exit/stay),
  the open menu (focus trap), move mode, MENU (context menu), then the dock rules (UP/DOWN/edges). Everything else
  uses standard focus search.
- **HOME mode** is prepared but inactive. When launched with `CATEGORY_HOME`, BACK doesn't exit. The manifest has no
  HOME filter in this build.

## What VOID never does

It doesn't disable, uninstall or hide apps at the system level ("hide" is a VOID preference), change system settings,
use accessibility services or key interception, request permissions, open network connections, or collect analytics.
