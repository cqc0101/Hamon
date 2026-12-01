package dev.hamon.wifi.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Looper
import android.os.SystemClock
import androidx.annotation.MainThread
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import dev.hamon.wifi.domain.WifiNetworkInfo
import java.io.Closeable
import java.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class PermissionStatus { GRANTED, DENIED, NOT_APPLICABLE }
enum class ScanPhase { STOPPED, BLOCKED, SCANNING, WAITING, RESULTS, ERROR }
enum class ResultsOrigin { NONE, CACHE, SYSTEM_UPDATED, SYSTEM_NOT_UPDATED }
enum class ScanNotice { NONE, REQUEST_BUDGET, SYSTEM_REJECTED, TIMEOUT, RESULTS_NOT_UPDATED }

data class WifiAccessState(
    val hasWifiHardware: Boolean = false,
    val fineLocation: PermissionStatus = PermissionStatus.DENIED,
    val nearbyWifiDevices: PermissionStatus = PermissionStatus.NOT_APPLICABLE,
    val locationEnabled: Boolean = false,
    val wifiEnabled: Boolean = false,
    val serviceError: String? = null
) {
    // NEARBY_WIFI_DEVICES is tracked separately: these scan APIs require FINE_LOCATION.
    val canScan: Boolean get() = hasWifiHardware && fineLocation == PermissionStatus.GRANTED &&
        locationEnabled && wifiEnabled && serviceError == null
}

data class WifiScannerState(
    val access: WifiAccessState = WifiAccessState(),
    val phase: ScanPhase = ScanPhase.STOPPED,
    val networks: List<WifiNetworkInfo> = emptyList(),
    val resultsOrigin: ResultsOrigin = ResultsOrigin.NONE,
    val notice: ScanNotice = ScanNotice.NONE,
    val retainedBssids: Set<String> = emptySet(),
    val lastResultsReceivedAt: Instant? = null,
    /** Time of a successful SYSTEM scan broadcast, not proof our request caused it. */
    val lastSystemUpdateAt: Instant? = null,
    val nextRequestElapsedRealtimeMillis: Long? = null,
    val message: String = "扫描尚未启动"
)

/**
 * Owns only applicationContext. All public mutations and close() run on the main thread.
 * Call start() in Activity.onStart(), stop() in onStop(), close() in ViewModel.onCleared().
 * Foreground polling only: no service, background location, wake lock, or permission prompt.
 */
class WifiScannerRepository(context: Context) : Closeable {
    private val appContext = context.applicationContext
    private val wifiManager = appContext.getSystemService(WifiManager::class.java)
    private val locationManager = appContext.getSystemService(LocationManager::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(WifiScannerState())
    val state: StateFlow<WifiScannerState> = mutableState.asStateFlow()
    private val budget = ScanRequestBudget()
    private val observations = RecentWifiObservations()
    private var timer: Job? = null
    private var timeout: Job? = null
    private var registered = false
    private var running = false
    private var closed = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (!running) return
            when (intent.action) {
                WifiManager.SCAN_RESULTS_AVAILABLE_ACTION -> {
                    timeout?.cancel()
                    timeout = null
                    if (!updateAccess()) return
                    val updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
                    readResults(if (updated) ResultsOrigin.SYSTEM_UPDATED else ResultsOrigin.SYSTEM_NOT_UPDATED)
                }
                WifiManager.WIFI_STATE_CHANGED_ACTION, LocationManager.MODE_CHANGED_ACTION -> {
                    if (updateAccess()) requestScan()
                }
            }
        }
    }

    @MainThread
    fun start() {
        assertMainThread()
        check(!closed) { "Repository is closed" }
        if (running) return
        running = true
        val filter = IntentFilter().apply {
            addAction(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION)
            addAction(WifiManager.WIFI_STATE_CHANGED_ACTION)
            addAction(LocationManager.MODE_CHANGED_ACTION)
        }
        try {
            // Only protected platform broadcasts. EXPORTED also admits Wi-Fi system components
            // using a privileged UID other than system. No custom or unprotected actions here.
            ContextCompat.registerReceiver(appContext, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
            registered = true
        } catch (exception: RuntimeException) {
            running = false
            reportError("无法注册扫描监听", exception)
            return
        }
        if (updateAccess()) {
            readResults(ResultsOrigin.CACHE)
            requestScan()
        }
        timer = scope.launch {
            while (isActive) {
                delay(ScanRequestBudget.MIN_INTERVAL_MILLIS)
                requestScan()
            }
        }
    }

    @MainThread
    fun stop() {
        assertMainThread()
        running = false
        timer?.cancel()
        timer = null
        timeout?.cancel()
        timeout = null
        if (registered) {
            try {
                appContext.unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered by the framework; cleanup remains idempotent.
            } finally {
                registered = false
            }
        }
        mutableState.value = mutableState.value.copy(
            phase = ScanPhase.STOPPED,
            notice = ScanNotice.NONE,
            nextRequestElapsedRealtimeMillis = null,
            message = "前台扫描已暂停；列表保留上次结果"
        )
    }

    /** Call after permission results or returning from Settings. Never launches system UI. */
    @MainThread
    fun refreshAccess() {
        assertMainThread()
        if (closed) return
        val allowed = updateAccess()
        if (allowed && running) requestScan()
    }

    @SuppressLint("MissingPermission") // updateAccess verifies FINE_LOCATION immediately before API calls.
    @Suppress("DEPRECATION") // Public startScan is still the available ordinary-app scan trigger.
    @MainThread
    fun requestScan() {
        assertMainThread()
        if (closed || !running || !updateAccess()) return
        if (mutableState.value.phase == ScanPhase.SCANNING) return
        val now = SystemClock.elapsedRealtime()
        val wait = budget.waitMillis(now)
        if (wait > 0) {
            mutableState.value = mutableState.value.copy(
                phase = ScanPhase.WAITING,
                notice = ScanNotice.REQUEST_BUDGET,
                nextRequestElapsedRealtimeMillis = now + wait,
                message = "等待扫描间隔；仍接收系统扫描广播"
            )
            return
        }
        try {
            budget.recordAttempt(now)
            val accepted = wifiManager?.startScan() == true
            mutableState.value = mutableState.value.copy(
                phase = if (accepted) ScanPhase.SCANNING else ScanPhase.WAITING,
                notice = if (accepted) ScanNotice.NONE else ScanNotice.SYSTEM_REJECTED,
                nextRequestElapsedRealtimeMillis = now + ScanRequestBudget.MIN_INTERVAL_MILLIS,
                message = if (accepted) "已请求扫描，等待系统结果" else
                    "系统未接受扫描请求：可能节流、空闲或硬件忙；保留旧结果"
            )
            if (accepted) {
                timeout?.cancel()
                timeout = scope.launch {
                    delay(15_000L)
                    if (running && mutableState.value.phase == ScanPhase.SCANNING) {
                        mutableState.value = mutableState.value.copy(
                            phase = ScanPhase.WAITING,
                            notice = ScanNotice.TIMEOUT,
                            message = "15 秒内未收到结果广播；保留旧结果并等待下一轮"
                        )
                    }
                }
            }
        } catch (exception: SecurityException) {
            handleSecurityException(exception)
        } catch (exception: RuntimeException) {
            reportError("请求扫描失败", exception)
        }
    }

    private fun inspectAccess(): WifiAccessState {
        val fine = if (hasPermission(Manifest.permission.ACCESS_FINE_LOCATION)) {
            PermissionStatus.GRANTED
        } else PermissionStatus.DENIED
        val nearby = if (Build.VERSION.SDK_INT >= 33) {
            if (hasPermission(Manifest.permission.NEARBY_WIFI_DEVICES)) PermissionStatus.GRANTED
            else PermissionStatus.DENIED
        } else PermissionStatus.NOT_APPLICABLE
        return try {
            WifiAccessState(
                hasWifiHardware = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_WIFI),
                fineLocation = fine,
                nearbyWifiDevices = nearby,
                locationEnabled = locationManager?.let { LocationManagerCompat.isLocationEnabled(it) } == true,
                wifiEnabled = wifiManager?.isWifiEnabled == true,
                serviceError = if (wifiManager == null || locationManager == null) "系统服务不可用" else null
            )
        } catch (exception: RuntimeException) {
            WifiAccessState(fineLocation = fine, nearbyWifiDevices = nearby,
                serviceError = "系统状态读取失败：${exception.javaClass.simpleName}")
        }
    }

    private fun updateAccess(): Boolean {
        val access = inspectAccess()
        val old = mutableState.value
        if (access.canScan) {
            mutableState.value = old.copy(access = access)
            return true
        }
        timeout?.cancel()
        timeout = null
        val reason = when {
            access.serviceError != null -> access.serviceError
            !access.hasWifiHardware -> "设备不支持 Wi-Fi"
            access.fineLocation != PermissionStatus.GRANTED -> "需要精确位置权限；仅大致位置无法扫描"
            !access.locationEnabled -> "请开启系统定位总开关（无需 GPS 卫星定位成功）"
            !access.wifiEnabled -> "请开启 Wi-Fi"
            else -> "扫描条件尚未满足"
        }
        val permissionsRevoked = access.fineLocation != PermissionStatus.GRANTED
        if (permissionsRevoked) observations.clear()
        mutableState.value = old.copy(
            access = access,
            phase = if (running) ScanPhase.BLOCKED else ScanPhase.STOPPED,
            notice = ScanNotice.NONE,
            networks = if (permissionsRevoked) emptyList() else old.networks,
            retainedBssids = if (permissionsRevoked) emptySet() else old.retainedBssids,
            resultsOrigin = if (permissionsRevoked) ResultsOrigin.NONE else old.resultsOrigin,
            lastResultsReceivedAt = if (permissionsRevoked) null else old.lastResultsReceivedAt,
            lastSystemUpdateAt = if (permissionsRevoked) null else old.lastSystemUpdateAt,
            nextRequestElapsedRealtimeMillis = null,
            message = reason
        )
        return false
    }

    @SuppressLint("MissingPermission")
    private fun readResults(origin: ResultsOrigin) {
        if (!updateAccess()) return
        try {
            val now = Instant.now()
            val elapsedMicros = SystemClock.elapsedRealtimeNanos() / 1000
            val networks = wifiManager?.scanResults.orEmpty()
                .map { WifiScanResultMapper.fromScanResult(it, now, elapsedMicros) }
                .filter { it.bssid.isNotBlank() }
                .groupBy { it.bssid.lowercase(java.util.Locale.ROOT) }
                .map { (_, observations) -> observations.maxBy { it.lastSeenElapsedRealtimeMicros ?: 0 } }
                .sortedByDescending { it.rssiDbm }
            val snapshot = observations.merge(networks, elapsedMicros)
            mutableState.value = mutableState.value.copy(
                phase = ScanPhase.RESULTS,
                notice = if (origin == ResultsOrigin.SYSTEM_NOT_UPDATED) ScanNotice.RESULTS_NOT_UPDATED else ScanNotice.NONE,
                networks = snapshot.networks,
                retainedBssids = snapshot.retainedBssids,
                resultsOrigin = origin,
                lastResultsReceivedAt = now,
                lastSystemUpdateAt = if (origin == ResultsOrigin.SYSTEM_UPDATED) now
                    else mutableState.value.lastSystemUpdateAt,
                message = when (origin) {
                    ResultsOrigin.SYSTEM_UPDATED -> "系统扫描结果已更新（可能来自系统或其他应用）"
                    ResultsOrigin.SYSTEM_NOT_UPDATED -> "系统报告扫描未更新；当前为缓存结果"
                    else -> "已读取系统缓存；每个网络保留真实观测时间"
                }
            )
        } catch (exception: SecurityException) {
            handleSecurityException(exception)
        } catch (exception: RuntimeException) {
            reportError("读取扫描结果失败", exception)
        }
    }

    private fun handleSecurityException(exception: SecurityException) {
        // Permissions can be revoked between check and Binder call.
        if (updateAccess()) reportError("系统拒绝 Wi-Fi 访问", exception)
    }

    private fun reportError(message: String, exception: RuntimeException) {
        mutableState.value = mutableState.value.copy(
            phase = ScanPhase.ERROR,
            message = "$message：${exception.javaClass.simpleName}"
        )
    }

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    private fun assertMainThread() {
        check(Looper.myLooper() == Looper.getMainLooper()) { "Use WifiScannerRepository on the main thread" }
    }

    @MainThread
    override fun close() {
        assertMainThread()
        if (closed) return
        stop()
        closed = true
        scope.cancel()
    }

    companion object {
        /** Request COARSE + FINE together on Android 12+ so precise selection is available. */
        fun runtimePermissions(): Array<String> = buildList {
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.NEARBY_WIFI_DEVICES)
        }.toTypedArray()
    }
}
