package app.voidtv.launcher

import org.junit.Assert.assertFalse
import org.junit.Test

class EditionTest {
    @Test fun standardBuildHasNoMusic() = assertFalse(BuildConfig.MUSIC)
}
