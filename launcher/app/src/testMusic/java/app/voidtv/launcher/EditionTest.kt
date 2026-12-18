package app.voidtv.launcher

import org.junit.Assert.assertTrue
import org.junit.Test

class EditionTest {
    @Test fun musicBuildHasMusic() = assertTrue(BuildConfig.MUSIC)
    @Test fun musicVersionNameIsSuffixed() = assertTrue(BuildConfig.VERSION_NAME.endsWith("-music"))
}
