package dev.hamon.wifi.update

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class UpdateInstallReceiverTest {
    @Test fun replacementReopensOnlyAfterRequestedInstall() {
        val app: Application = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("hamon_update", Context.MODE_PRIVATE)
        val receiver = UpdateInstallReceiver()
        receiver.onReceive(app, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertNull(shadowOf(app).nextStartedActivity)
        prefs.edit().putBoolean("reopen", true).commit()
        receiver.onReceive(app, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertNotNull(shadowOf(app).nextStartedActivity)
        assertFalse(prefs.getBoolean("reopen", true))
    }
    @Test fun cancelledInstallClearsRestartRequest() {
        val app: Application = RuntimeEnvironment.getApplication()
        val prefs = app.getSharedPreferences("hamon_update", Context.MODE_PRIVATE)
        prefs.edit().putBoolean("reopen", true).commit()
        UpdateInstallReceiver().onReceive(app, Intent("${app.packageName}.INSTALL_RESULT")
            .putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE_ABORTED))
        assertFalse(prefs.getBoolean("reopen", true))
    }
}
