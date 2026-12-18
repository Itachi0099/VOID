package app.voidtv.launcher.platform.media

import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.voidtv.launcher.BuildConfig
import app.voidtv.launcher.core.media.PlaybackInfo
import app.voidtv.launcher.core.media.ProviderStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Standard edition: no listener service is declared, so access can never be granted and the provider stays inert. */
@RunWith(AndroidJUnit4::class)
class StandardEditionTest {
    private val instr = InstrumentationRegistry.getInstrumentation()
    private val ctx = instr.targetContext

    @Test
    fun noServicesNoPermissionsNoAccess() {
        assertFalse(BuildConfig.MUSIC)
        @Suppress("DEPRECATION")
        val pi = ctx.packageManager.getPackageInfo(ctx.packageName, PackageManager.GET_SERVICES or PackageManager.GET_PERMISSIONS)
        assertTrue(pi.services.isNullOrEmpty())
        assertTrue(pi.requestedPermissions.isNullOrEmpty())
        assertFalse(NotificationAccess.granted(ctx))

        val got = ArrayList<PlaybackInfo?>()
        val p = MediaSessionPlaybackProvider(ctx, NotificationAccess.component(ctx))
        instr.runOnMainSync { p.start { got += it }; p.stop() }
        assertEquals(ProviderStatus.NEEDS_ACCESS, p.status)
        assertEquals(1, got.size)
        assertNull(got[0])
    }
}
