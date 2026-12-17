package app.voidtv.launcher.core

import java.text.Collator
import java.util.Locale

/**
 * Turns the raw list returned by the platform into what VOID shows:
 * no VOID itself, one entry per package, alphabetical (locale-aware, case-insensitive).
 */
object AppCatalog {

    fun build(raw: List<AppEntry>, selfPackage: String, locale: Locale = Locale.getDefault()): List<AppEntry> {
        val collator = Collator.getInstance(locale).apply { strength = Collator.PRIMARY }
        return raw.asSequence()
            .filter { it.packageName != selfPackage }
            .distinctBy { it.packageName }
            .map { it.copy(label = it.label.trim().ifEmpty { it.packageName }) }
            .sortedWith { a, b ->
                val byLabel = collator.compare(a.label, b.label)
                if (byLabel != 0) byLabel else a.packageName.compareTo(b.packageName)
            }
            .toList()
    }

    /** Apps the user has not hidden from VOID. Hiding never touches the underlying package. */
    fun visible(all: List<AppEntry>, hidden: Set<String>): List<AppEntry> =
        if (hidden.isEmpty()) all else all.filter { it.packageName !in hidden }
}
