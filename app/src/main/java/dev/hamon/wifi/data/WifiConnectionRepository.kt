package dev.hamon.wifi.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.annotation.MainThread
import androidx.core.content.ContextCompat
import java.io.Closeable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Wi-Fi transport callbacks also work when the default application network is a VPN. */
class WifiConnectionRepository(context: Context) : Closeable {
    private val app = context.applicationContext
    private val connectivity = app.getSystemService(ConnectivityManager::class.java)
    private val wifi = app.getSystemService(WifiManager::class.java)
    private val mutableBssids = MutableStateFlow<Set<String>>(emptySet())
    val connectedBssids = mutableBssids.asStateFlow()
    private val associations = linkedMapOf<Network, String>()
    private var callback: ConnectivityManager.NetworkCallback? = null
    private var running = false
    private var generation = 0

    @MainThread
    @SuppressLint("MissingPermission")
    fun start() {
        checkMain()
        if (running) return
        running = true
        if (!hasLocation() || connectivity == null) return
        val currentGeneration = ++generation
        val listener = if (Build.VERSION.SDK_INT >= 31) {
            object : ConnectivityManager.NetworkCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO) {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    accept(network, capabilities, currentGeneration)
                }
                override fun onLost(network: Network) { lost(network, currentGeneration) }
            }
        } else {
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    accept(network, capabilities, currentGeneration)
                }
                override fun onLost(network: Network) { lost(network, currentGeneration) }
            }
        }
        try {
            val request = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
            connectivity.registerNetworkCallback(request, listener, Handler(Looper.getMainLooper()))
            callback = listener
        } catch (_: RuntimeException) {
            mutableBssids.value = emptySet()
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun accept(network: Network, capabilities: NetworkCapabilities, token: Int) {
        if (!running || token != generation) return
        if (!hasLocation()) { associations.clear(); publish(); return }
        val info = try {
            if (!capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) null
            else if (Build.VERSION.SDK_INT >= 31) capabilities.transportInfo as? WifiInfo
            else wifi?.connectionInfo
        } catch (_: RuntimeException) { null }
        val bssid = normalizeConnectedBssid(info?.bssid)
        if (bssid == null) associations.remove(network) else associations[network] = bssid
        publish()
    }

    private fun lost(network: Network, token: Int) {
        if (!running || token != generation) return
        associations.remove(network)
        publish()
    }
    private fun publish() { mutableBssids.value = associations.values.toSet() }
    private fun hasLocation() = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    @MainThread
    fun refreshAccess() {
        checkMain()
        if (running) { stop(); start() }
    }

    @MainThread
    fun stop() {
        checkMain()
        running = false
        generation++
        callback?.let { try { connectivity?.unregisterNetworkCallback(it) } catch (_: RuntimeException) { } }
        callback = null
        associations.clear()
        publish()
    }

    private fun checkMain() = check(Looper.myLooper() == Looper.getMainLooper()) { "Use on main thread" }
    override fun close() { stop() }
}

internal fun normalizeConnectedBssid(value: String?): String? = value?.lowercase(java.util.Locale.ROOT)
    ?.takeIf { it.matches(Regex("(?:[0-9a-f]{2}:){5}[0-9a-f]{2}")) &&
        it !in setOf("02:00:00:00:00:00", "00:00:00:00:00:00", "ff:ff:ff:ff:ff:ff") }
