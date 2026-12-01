package dev.hamon.wifi.data

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WifiScanCoordinatorTest {
    @Test fun standardModeNeverRequestsRoot() {
        var calls = 0
        val coordinator = WifiScanCoordinator(RuntimeEnvironment.getApplication(), RootWifiScanner(RootCommandRunner { _, _ ->
            calls++; RootCommandResult(0, "uid=0(root)")
        }))
        try { coordinator.start(); shadowOf(android.os.Looper.getMainLooper()).idle(); assertEquals(0, calls) }
        finally { coordinator.close() }
    }
    @Test fun deniedRootFallsBackAndStopsCleanly() {
        val app: Application = RuntimeEnvironment.getApplication()
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_WIFI, true)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(app.getSystemService(LocationManager::class.java)).setLocationEnabled(true)
        @Suppress("DEPRECATION")
        app.getSystemService(WifiManager::class.java).isWifiEnabled = true
        var failed = false
        val coordinator = WifiScanCoordinator(app,
            RootWifiScanner(RootCommandRunner { _, _ -> RootCommandResult(1, "denied") }), { failed = true })
        try {
            coordinator.setRootEnabled(true)
            coordinator.start()
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertTrue(failed)
            assertTrue(coordinator.rootStatus.value.contains("回退"))
            assertTrue(coordinator.state.value.access.canScan)
            coordinator.stop()
            assertEquals(ScanPhase.STOPPED, coordinator.state.value.phase)
        } finally { coordinator.close() }
    }
}
