package dev.hamon.wifi.data

import android.content.Context
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Instant

/** One foreground owner selects exactly one active scanner; framework remains the fallback. */
class WifiScanCoordinator(
    context: Context, private val root: RootWifiScanner = RootWifiScanner(),
    private val onRootUnavailable: () -> Unit = {}
) : java.io.Closeable {
    private val standard = WifiScannerRepository(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mutableState = MutableStateFlow(standard.state.value)
    val state = mutableState.asStateFlow()
    private val mutableStatus = MutableStateFlow("标准 WifiManager 模式")
    val rootStatus = mutableStatus.asStateFlow()
    private var requestedRoot = false
    private var rootActive = false
    private var running = false
    private var rootJob: Job? = null
    private val rootObservations = RecentWifiObservations()
    init { scope.launch { standard.state.collect { if (!rootActive) mutableState.value = it } } }

    fun setRootEnabled(enabled: Boolean) {
        if (requestedRoot == enabled) return
        requestedRoot = enabled
        if (!enabled) mutableStatus.value = "标准 WifiManager 模式"
        if (running) { stop(); start() }
    }
    fun start() {
        if (running) return
        running = true
        if (!requestedRoot) { standard.start(); return }
        rootActive = true
        standard.refreshAccess()
        mutableState.value = standard.state.value.copy(message = "正在检查 Root 主动扫描")
        rootJob = scope.launch {
            mutableStatus.value = "正在请求 su 授权"
            if (!root.hasRoot()) { fallback("未获得 su 权限，已回退标准扫描"); return@launch }
            mutableStatus.value = "Root 主动扫描 · 前台约 8 秒间隔"
            while (isActive && running) {
                standard.refreshAccess()
                val access = standard.state.value.access
                if (!access.canScan) {
                    if (access.fineLocation != PermissionStatus.GRANTED) rootObservations.clear()
                    mutableState.value = standard.state.value.copy(phase = ScanPhase.BLOCKED)
                } else {
                    mutableState.value = mutableState.value.copy(access = access, phase = ScanPhase.SCANNING,
                        nextRequestElapsedRealtimeMillis = null, notice = ScanNotice.NONE)
                    try {
                        val networks = root.scan().sortedByDescending { it.rssiDbm }
                        val now = Instant.now()
                        val snapshot = rootObservations.merge(networks, android.os.SystemClock.elapsedRealtimeNanos() / 1000)
                        mutableState.value = WifiScannerState(access = access, phase = ScanPhase.RESULTS,
                            networks = snapshot.networks, retainedBssids = snapshot.retainedBssids, resultsOrigin = ResultsOrigin.SYSTEM_UPDATED,
                            lastResultsReceivedAt = now, lastSystemUpdateAt = now, message = "Root 主动扫描已更新")
                    } catch (cancelled: CancellationException) { throw cancelled }
                    catch (_: Exception) { fallback("iw 或驱动不可用，已回退标准扫描"); return@launch }
                }
                delay(8_000)
            }
        }
    }
    private fun fallback(reason: String) {
        rootActive = false
        requestedRoot = false
        mutableStatus.value = reason
        onRootUnavailable()
        if (running) standard.start()
    }
    fun requestScan() {
        if (!running) return
        if (!rootActive) standard.requestScan()
        else if (mutableState.value.phase != ScanPhase.SCANNING) { stop(); start() }
    }
    fun refreshAccess() {
        standard.refreshAccess()
        if (rootActive && mutableState.value.phase != ScanPhase.SCANNING) { stop(); start() }
    }
    fun stop() {
        running = false
        rootJob?.cancel(); rootJob = null
        rootActive = false
        standard.stop()
    }
    override fun close() { stop(); standard.close(); scope.cancel() }
}
