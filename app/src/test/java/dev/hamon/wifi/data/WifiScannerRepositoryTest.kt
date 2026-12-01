package dev.hamon.wifi.data

import android.Manifest
import android.app.Application
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.net.wifi.ScanResult
import android.os.Looper
import android.os.SystemClock
import java.time.Duration
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WifiScannerRepositoryTest {
    private val application: Application get() = RuntimeEnvironment.getApplication()

    private fun enableSystem() {
        shadowOf(application.packageManager).setSystemFeature(PackageManager.FEATURE_WIFI, true)
        shadowOf(application.getSystemService(LocationManager::class.java)).setLocationEnabled(true)
        @Suppress("DEPRECATION")
        application.getSystemService(WifiManager::class.java).isWifiEnabled = true
    }

    @Test fun nearbyPermissionAloneCannotUnlockScan() {
        enableSystem()
        shadowOf(application).grantPermissions(Manifest.permission.NEARBY_WIFI_DEVICES)
        shadowOf(application).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val repository = WifiScannerRepository(application)
        try {
            repository.start()
            assertEquals(ScanPhase.BLOCKED, repository.state.value.phase)
            assertEquals(PermissionStatus.DENIED, repository.state.value.access.fineLocation)
            assertEquals(PermissionStatus.GRANTED, repository.state.value.access.nearbyWifiDevices)
            assertFalse(repository.state.value.access.canScan)
        } finally { repository.close() }
    }

    @Config(sdk = [31, 33])
    @Test fun fineLocationCanScanWithoutNearbyAndStoppedReceiverIgnoresBroadcast() {
        enableSystem()
        shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(application).denyPermissions(Manifest.permission.NEARBY_WIFI_DEVICES)
        val repository = WifiScannerRepository(application)
        try {
            repository.start()
            repository.start() // Idempotent registration.
            assertTrue(repository.state.value.access.canScan)
            repository.stop()
            val stopped = repository.state.value
            application.sendBroadcast(Intent(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
                .putExtra(WifiManager.EXTRA_RESULTS_UPDATED, true))
            shadowOf(android.os.Looper.getMainLooper()).idle()
            assertEquals(stopped, repository.state.value)
            repository.stop()
        } finally { repository.close() }
    }

    @Test fun locationSwitchIsRequiredAndPermissionRevocationBlocks() {
        enableSystem()
        shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(application.getSystemService(WifiManager::class.java)).setScanResults(listOf(cachedResult()))
        val repository = WifiScannerRepository(application)
        try {
            repository.start()
            assertEquals(1, repository.state.value.networks.size)
            shadowOf(application.getSystemService(LocationManager::class.java)).setLocationEnabled(false)
            repository.refreshAccess()
            assertEquals(ScanPhase.BLOCKED, repository.state.value.phase)
            shadowOf(application.getSystemService(LocationManager::class.java)).setLocationEnabled(true)
            shadowOf(application).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
            repository.refreshAccess()
            assertFalse(repository.state.value.access.canScan)
            assertTrue(repository.state.value.networks.isEmpty())
        } finally { repository.close() }
    }

    @Test fun rejectedRequestAndFailedBroadcastPreserveCachedObservations() {
        enableSystem()
        shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val wifi = shadowOf(application.getSystemService(WifiManager::class.java))
        wifi.setStartScanSucceeds(false)
        wifi.setScanResults(listOf(cachedResult()))
        val repository = WifiScannerRepository(application)
        try {
            repository.start()
            assertEquals(ScanPhase.WAITING, repository.state.value.phase)
            assertEquals(ScanNotice.SYSTEM_REJECTED, repository.state.value.notice)
            assertEquals(ResultsOrigin.CACHE, repository.state.value.resultsOrigin)
            val cached = repository.state.value.networks.single()
            application.sendBroadcast(Intent(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
                .putExtra(WifiManager.EXTRA_RESULTS_UPDATED, false))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(ResultsOrigin.SYSTEM_NOT_UPDATED, repository.state.value.resultsOrigin)
            assertEquals(ScanNotice.RESULTS_NOT_UPDATED, repository.state.value.notice)
            assertEquals(cached.lastSeenElapsedRealtimeMicros,
                repository.state.value.networks.single().lastSeenElapsedRealtimeMicros)
            assertNull(repository.state.value.lastSystemUpdateAt)
        } finally { repository.close() }
    }

    @Test fun acceptedRequestTimesOutWithoutBroadcast() {
        enableSystem()
        shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        shadowOf(application.getSystemService(WifiManager::class.java)).setStartScanSucceeds(true)
        val repository = WifiScannerRepository(application)
        try {
            repository.start()
            assertEquals(ScanPhase.SCANNING, repository.state.value.phase)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(16))
            assertEquals(ScanPhase.WAITING, repository.state.value.phase)
            assertTrue(repository.state.value.message.contains("15 秒"))
            assertEquals(ScanNotice.TIMEOUT, repository.state.value.notice)
        } finally { repository.close() }
    }

    @Test fun partialBandResultsDoNotErase24GhzAndRevocationClearsTheCache() {
        enableSystem()
        shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val wifi = shadowOf(application.getSystemService(WifiManager::class.java))
        val ap24 = cachedResult()
        val ap5 = cachedResult().apply { BSSID = "02:00:00:00:00:05"; frequency = 5180 }
        wifi.setScanResults(listOf(ap24, ap5))
        val repository = WifiScannerRepository(application)
        try {
            repository.start()
            wifi.setScanResults(listOf(ap5))
            application.sendBroadcast(Intent(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION).putExtra(WifiManager.EXTRA_RESULTS_UPDATED, true))
            shadowOf(Looper.getMainLooper()).idle()
            assertEquals(2, repository.state.value.networks.size)
            assertTrue(repository.state.value.retainedBssids.contains(ap24.BSSID.lowercase()))
            shadowOf(application).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
            repository.refreshAccess()
            wifi.setScanResults(emptyList())
            shadowOf(application).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
            repository.refreshAccess()
            application.sendBroadcast(Intent(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION).putExtra(WifiManager.EXTRA_RESULTS_UPDATED, true))
            shadowOf(Looper.getMainLooper()).idle()
            assertTrue(repository.state.value.networks.isEmpty())
        } finally { repository.close() }
    }

    @Suppress("DEPRECATION")
    private fun cachedResult(): ScanResult = ScanResult().apply {
        SSID = "Cached AP"
        BSSID = "02:00:00:00:00:01"
        frequency = 2412
        level = -55
        capabilities = "[ESS]"
        timestamp = (SystemClock.elapsedRealtimeNanos() / 1000 - 1_000_000).coerceAtLeast(1)
    }
}
