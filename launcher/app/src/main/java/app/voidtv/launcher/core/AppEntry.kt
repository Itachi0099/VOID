package app.voidtv.launcher.core

/** One launchable TV application. Pure data: no Android types, so catalogue logic is unit-testable. */
data class AppEntry(
    val packageName: String,
    val activityName: String,
    val label: String,
)
