package app.voidtv.launcher.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class AppCatalogTest {
    private fun e(pkg: String, label: String, act: String = "$pkg.Main") = AppEntry(pkg, act, label)

    @Test fun excludesSelf() {
        val out = AppCatalog.build(listOf(e("app.voidtv.launcher", "VOID"), e("a", "Alpha")), "app.voidtv.launcher")
        assertEquals(listOf("a"), out.map { it.packageName })
    }

    @Test fun oneEntryPerPackage() {
        val out = AppCatalog.build(listOf(e("p", "One", "p.A"), e("p", "One again", "p.B"), e("q", "Q")), "self")
        assertEquals(listOf("p", "q"), out.map { it.packageName })
        assertEquals("p.A", out.first().activityName) // first entry wins, deterministically
    }

    @Test fun alphabeticalCaseInsensitive() {
        val out = AppCatalog.build(listOf(e("1", "netflix"), e("2", "Amazon"), e("3", "YouTube"), e("4", "apple")), "self", Locale.UK)
        assertEquals(listOf("Amazon", "apple", "netflix", "YouTube"), out.map { it.label })
    }

    @Test fun tieBreaksOnPackageAndTrimsLabels() {
        val out = AppCatalog.build(listOf(e("b.pkg", " Same "), e("a.pkg", "Same")), "self", Locale.UK)
        assertEquals(listOf("a.pkg", "b.pkg"), out.map { it.packageName })
        assertEquals("Same", out[1].label)
    }

    @Test fun blankLabelFallsBackToPackage() {
        assertEquals("x.y", AppCatalog.build(listOf(e("x.y", "  ")), "self").single().label)
    }

    @Test fun hiddenAppsAreFilteredOnlyInVoid() {
        val all = listOf(e("a", "A"), e("b", "B"))
        assertEquals(listOf("b"), AppCatalog.visible(all, setOf("a")).map { it.packageName })
        assertEquals(2, all.size) // underlying list untouched
    }
}
