package dev.hamon.wifi.data

import android.Manifest
import android.app.Application
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetwork
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 35])
class WifiConnectionRepositoryTest {
    @Test fun deniedPermissionDoesNotPublishRedactedIdentityAndCleanupIsIdempotent() {
        val app: Application = RuntimeEnvironment.getApplication()
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val repository = WifiConnectionRepository(app)
        repository.start()
        assertTrue(repository.connectedBssids.value.isEmpty())
        repository.stop()
        repository.stop()
        repository.close()
    }

    @Test fun placeholdersNeverHighlightAnAp() {
        listOf(null, "", "02:00:00:00:00:00", "00:00:00:00:00:00", "FF:FF:FF:FF:FF:FF", "not-a-bssid").forEach {
            assertNull(normalizeConnectedBssid(it))
        }
        assertEquals("a2:10:20:30:40:01", normalizeConnectedBssid("A2:10:20:30:40:01"))
    }

    @Config(sdk = [35])
    @Test fun connectionLossRevocationAndLateCallbacksCannotKeepStaleHighlight() {
        val app: Application = RuntimeEnvironment.getApplication()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
        val manager = shadowOf(app.getSystemService(ConnectivityManager::class.java))
        val repository = WifiConnectionRepository(app)
        try {
            repository.start()
            val callback = manager.networkCallbacks.single()
            val network = ShadowNetwork.newInstance(42)
            val capabilities = ShadowNetworkCapabilities.newInstance()
            shadowOf(capabilities).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            shadowOf(capabilities).setTransportInfo(WifiInfo.Builder().setBssid("A2:10:20:30:40:01").build())
            callback.onCapabilitiesChanged(network, capabilities)
            assertEquals(setOf("a2:10:20:30:40:01"), repository.connectedBssids.value)
            callback.onLost(network)
            assertTrue(repository.connectedBssids.value.isEmpty())
            callback.onCapabilitiesChanged(network, capabilities)
            shadowOf(app).denyPermissions(Manifest.permission.ACCESS_FINE_LOCATION)
            callback.onCapabilitiesChanged(network, capabilities)
            assertTrue(repository.connectedBssids.value.isEmpty())
            repository.stop()
            assertTrue(manager.networkCallbacks.isEmpty())
            callback.onCapabilitiesChanged(network, capabilities)
            assertTrue(repository.connectedBssids.value.isEmpty())
        } finally { repository.close() }
    }
}
