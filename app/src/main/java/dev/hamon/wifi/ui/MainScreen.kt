package dev.hamon.wifi.ui

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Sort
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.hamon.wifi.data.PermissionStatus
import dev.hamon.wifi.data.ResultsOrigin
import dev.hamon.wifi.data.ScanNotice
import dev.hamon.wifi.data.ScanPhase
import dev.hamon.wifi.data.WifiScannerState
import dev.hamon.wifi.domain.WifiNetworkInfo
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    state: WifiScannerState,
    connectedBssids: Set<String> = emptySet(),
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onScan: () -> Unit,
    initialDestination: MainDestination = MainDestination.ACCESS_POINTS,
    onExport: ((List<WifiNetworkInfo>) -> Unit)? = null,
    vendorLookup: (String) -> String = { "未知厂商" },
    settingsContent: (@Composable () -> Unit)? = null
) {
    var destination by rememberSaveable { mutableStateOf(initialDestination) }
    var previous by rememberSaveable { mutableStateOf(MainDestination.ACCESS_POINTS) }
    BackHandler(enabled = destination == MainDestination.SETTINGS) { destination = previous }
    val scene = rememberGraphicsLayer()
    var filter by rememberSaveable { mutableStateOf(BandFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(NetworkSort.RSSI) }
    var query by rememberSaveable { mutableStateOf("") }
    var graphBand by rememberSaveable { mutableStateOf(GraphBand.GHZ_2_4) }
    var sortMenu by remember { mutableStateOf(false) }
    var elapsedMillis by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) { elapsedMillis = SystemClock.elapsedRealtime(); delay(1_000) }
        }
    }
    val visible = remember(state.networks, filter, query, sort) { presentNetworks(state.networks, filter, query, sort) }
    val waitSeconds = state.nextRequestElapsedRealtimeMillis?.let {
        ((it - elapsedMillis + 999) / 1000).coerceAtLeast(0)
    } ?: 0L
    val lastSeen = state.networks.mapNotNull { it.ageMillis(elapsedMillis * 1000) }.minOrNull()
    fun chooseBand(value: BandFilter) {
        filter = value
        if (value == BandFilter.GHZ_2_4) graphBand = GraphBand.GHZ_2_4
        if (value == BandFilter.GHZ_5) graphBand = GraphBand.GHZ_5
        if (value == BandFilter.GHZ_6) graphBand = GraphBand.GHZ_6
    }
    Box(Modifier.fillMaxSize()) {
    Box(Modifier.fillMaxSize().drawWithContent {
        scene.record { this@drawWithContent.drawContent() }
        drawLayer(scene)
    }) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (destination == MainDestination.SETTINGS) {
                TopAppBar(title = { Text("设置", fontSize = 23.sp, fontWeight = FontWeight.SemiBold) },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background))
            } else {
            Column(Modifier.background(MaterialTheme.colorScheme.background)) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("Hamon", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.6).sp)
                            Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(5.dp)) {
                                Text("${state.networks.size} AP", Modifier.padding(horizontal = 7.dp, vertical = 4.dp).testTag("ap_count"),
                                    fontSize = 11.sp, fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = onScan, enabled = state.access.canScan &&
                            state.phase != ScanPhase.SCANNING && waitSeconds == 0L,
                            modifier = Modifier.testTag("refresh")) {
                            if (state.phase == ScanPhase.SCANNING) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 1.5.dp)
                            else Icon(Icons.Outlined.Refresh, "手动刷新")
                        }
                        if (onExport != null) IconButton(onClick = { onExport(visible.toList()) }, enabled = visible.isNotEmpty()) {
                            Icon(Icons.Outlined.Share, "导出当前列表")
                        }
                    }
                )
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        BandFilter.entries.forEach { band ->
                            FilterChip(selected = filter == band, onClick = { chooseBand(band) },
                                label = { Text(band.label, fontSize = 11.sp) }, modifier = Modifier.testTag("filter_${band.name}"))
                        }
                    }
                    Box {
                        IconButton(onClick = { sortMenu = true }, modifier = Modifier.testTag("sort")) {
                            Icon(Icons.AutoMirrored.Outlined.Sort, "排序：${sort.label}")
                        }
                        DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                            NetworkSort.entries.forEach { choice ->
                                DropdownMenuItem(text = { Text(choice.label) }, onClick = { sort = choice; sortMenu = false },
                                    modifier = Modifier.testTag("sort_${choice.name}"))
                            }
                        }
                    }
                }
                OutlinedTextField(value = query, onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).testTag("search"),
                    placeholder = { Text("搜索 SSID 或 BSSID", fontSize = 12.sp) }, singleLine = true,
                    shape = RoundedCornerShape(10.dp), leadingIcon = { Icon(Icons.Outlined.Search, null, Modifier.size(19.dp)) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Outlined.Close, "清除搜索") } },
                    textStyle = MaterialTheme.typography.bodyMedium)
                Row(Modifier.fillMaxWidth().padding(horizontal = 17.dp, vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("显示 ${visible.size} / ${state.networks.size}", Modifier.testTag("visible_count"),
                        fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, fontFamily = FontFamily.Monospace)
                    Text(when {
                        state.phase == ScanPhase.SCANNING -> "扫描中"
                        waitSeconds > 0 -> "${waitSeconds}s 后可刷新"
                        state.resultsOrigin == ResultsOrigin.CACHE || state.resultsOrigin == ResultsOrigin.SYSTEM_NOT_UPDATED -> "缓存结果"
                        lastSeen != null -> "最近观测 ${lastSeen / 1000}s 前"
                        state.networks.isNotEmpty() -> "观测时间未知"
                        else -> "等待扫描"
                    }, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (destination != MainDestination.SETTINGS)
                ScanStatusBanner(state, waitSeconds, onRequestPermissions, onOpenAppSettings, onOpenLocationSettings, onOpenWifiSettings)
            if (destination == MainDestination.ACCESS_POINTS) {
                LazyColumn(Modifier.fillMaxSize().testTag("ap_list"), contentPadding = PaddingValues(bottom = 110.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Spacer(Modifier.height(3.dp)) }
                    if (visible.isEmpty()) item {
                        EmptyState(if (state.networks.isEmpty()) "尚无接入点" else "没有匹配结果",
                            if (state.networks.isEmpty()) "开启 Wi-Fi、精确位置与系统定位后刷新。" else "尝试其他频段或搜索关键词。")
                    }
                    items(visible, key = { it.bssid.lowercase(java.util.Locale.ROOT) }) { network ->
                        WifiListItem(network, connectedBssids.any { it.equals(network.bssid, true) },
                            Modifier.padding(horizontal = 16.dp).testTag("ap_${network.bssid}"), vendorLookup(network.bssid),
                            network.ageMillis(elapsedMillis * 1000), state.retainedBssids.any { it.equals(network.bssid, true) })
                    }
                    item {
                        Text("按 BSSID 区分 · 保留最近 3 分钟观测 · ${state.retainedBssids.size} 个待复测", Modifier.padding(18.dp),
                            fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else if (destination == MainDestination.SPECTRUM) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 110.dp)) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("信道信号包络", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GraphBand.entries.forEach { band ->
                                FilterChip(selected = graphBand == band,
                                    onClick = { graphBand = band; chooseBand(when (band) {
                                        GraphBand.GHZ_2_4 -> BandFilter.GHZ_2_4
                                        GraphBand.GHZ_5 -> BandFilter.GHZ_5
                                        GraphBand.GHZ_6 -> BandFilter.GHZ_6
                                    }) },
                                    label = { Text(band.label, fontSize = 10.sp) }, modifier = Modifier.testTag("graph_${band.name}"))
                            }
                        }
                    }
                    SpectrumContent(visible, graphBand, connectedBssids,
                        state.networks.count { it.band == graphBand.wifiBand }, onClearSearch = { query = "" })
                }
            } else if (destination == MainDestination.ANALYSIS) {
                ChannelAnalysisScreen(state.networks, graphBand.wifiBand, connectedBssids, elapsedMillis * 1000)
            } else {
                if (settingsContent != null) settingsContent() else EmptyState("设置", "主题、扫描模式和应用更新")
            }
        }
    }
    }
    PrismNavigationBar(scene, destination, onSelect = { selected ->
        if (selected == MainDestination.SETTINGS && destination != MainDestination.SETTINGS) previous = destination
        destination = selected
    }, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun ScanStatusBanner(
    state: WifiScannerState, waitSeconds: Long, onPermissions: () -> Unit,
    onAppSettings: () -> Unit, onLocationSettings: () -> Unit, onWifiSettings: () -> Unit
) {
    val banner = when {
        state.access.fineLocation != PermissionStatus.GRANTED -> Banner("需要精确位置权限", "仅大致位置无法扫描附近 AP。", "授权", onPermissions, "设置", onAppSettings)
        !state.access.locationEnabled -> Banner("系统定位未开启", "开启定位总开关后可读取附近 AP。", "定位设置", onLocationSettings)
        !state.access.wifiEnabled -> Banner("Wi-Fi 未开启", "开启无线网络后刷新。", "Wi-Fi 设置", onWifiSettings)
        !state.access.hasWifiHardware || state.access.serviceError != null -> Banner("Wi-Fi 暂不可用", "请检查设备是否支持并已启用 Wi-Fi。", "系统设置", onWifiSettings)
        state.notice == ScanNotice.REQUEST_BUDGET -> Banner("扫描间隔", "${waitSeconds}s 后可再次请求，当前保留上次结果。", "Wi-Fi 设置", onWifiSettings)
        state.notice == ScanNotice.SYSTEM_REJECTED || state.notice == ScanNotice.RESULTS_NOT_UPDATED ->
            Banner("扫描暂未更新", "可能受到系统节流或硬件繁忙影响，当前保留缓存。", "Wi-Fi 设置", onWifiSettings)
        state.notice == ScanNotice.TIMEOUT -> Banner("扫描等待超时", "尚未收到新结果，将在下一轮重试。", "Wi-Fi 设置", onWifiSettings)
        state.phase == ScanPhase.ERROR -> Banner("扫描暂不可用", "请检查权限和无线网络设置后重试。", "应用设置", onAppSettings)
        else -> null
    } ?: return
    Surface(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp).testTag("status_banner"),
        color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(9.dp)) {
        Row(Modifier.padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Info, null, Modifier.size(17.dp), tint = MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(banner.title, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Text(banner.detail, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column {
                TextButton(onClick = banner.action) { Text(banner.actionLabel, fontSize = 10.sp) }
                if (banner.secondary != null) TextButton(onClick = banner.secondary) { Text(banner.secondaryLabel.orEmpty(), fontSize = 10.sp) }
            }
        }
    }
}

private data class Banner(val title: String, val detail: String, val actionLabel: String,
    val action: () -> Unit, val secondaryLabel: String? = null, val secondary: (() -> Unit)? = null)

@Composable
private fun SpectrumContent(networks: List<WifiNetworkInfo>, band: GraphBand, connectedBssids: Set<String>,
    unfilteredCount: Int, onClearSearch: () -> Unit) {
    val envelopes = remember(networks, band) { spectrumEnvelopes(networks, band) }
    val plotted = envelopes.map { it.network }.distinctBy { it.bssid }
    val missingCenters = networks.count { it.band == band.wifiBand && it.channel in band.channelRange && it.frequencyRanges.isEmpty() }
    Text("${plotted.size} AP · 横向滑动查看完整信道", Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp)
    if (band == GraphBand.GHZ_6) Text("蓝色刻度标记 PSC 优先发现信道", Modifier.padding(horizontal = 16.dp),
        color = MaterialTheme.colorScheme.primary, fontSize = 10.sp)
    ChannelGraphCanvas(networks, band, Modifier.padding(top = 8.dp), connectedBssids)
    if (plotted.isEmpty()) {
        if (unfilteredCount > 0) TextButton(onClick = onClearSearch) { Text("清除搜索，查看该频段 $unfilteredCount 个 AP", fontSize = 12.sp) }
        else Text("尚未收到该频段观测，等待下一轮扫描。", Modifier.padding(16.dp), fontSize = 12.sp)
    }
    if (missingCenters > 0) Text("$missingCenters 个 AP 的宽中心未知：虚线仅表示已确认的主 20 MHz。",
        Modifier.padding(horizontal = 16.dp, vertical = 6.dp), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text("扫描信号示意，非实测频谱功率。拥挤标签会错位避让；完整名称见图例。",
        Modifier.padding(horizontal = 16.dp, vertical = 8.dp), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    plotted.forEach { network ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            Box(Modifier.size(7.dp).background(spectrumColor(network.bssid, LocalHamonDark.current), RoundedCornerShape(2.dp)))
            Text(network.displaySsid, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 11.sp)
            Text("CH ${network.channel}  ${network.rssiDbm} dBm", fontFamily = FontFamily.Monospace, fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    Spacer(Modifier.height(12.dp))
}

@Composable
private fun EmptyState(title: String, description: String) {
    Column(Modifier.fillMaxWidth().padding(28.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
        Text(description, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Preview(name = "Hamon · AP 列表", widthDp = 412, heightDp = 892)
@Composable
private fun MainListPreview() { PreviewMainScreen() }

@Preview(name = "Hamon · 频谱波形", widthDp = 412, heightDp = 892)
@Composable
private fun MainSpectrumPreview() { PreviewMainScreen(MainDestination.SPECTRUM) }

@Preview(name = "Hamon · 缺少权限", widthDp = 360, heightDp = 800)
@Composable
private fun MissingPermissionPreview() {
    HamonTheme { MainScreen(WifiScannerState(), onRequestPermissions = {}, onOpenAppSettings = {},
        onOpenLocationSettings = {}, onOpenWifiSettings = {}, onScan = {}) }
}

@Composable
private fun PreviewMainScreen(destination: MainDestination = MainDestination.ACCESS_POINTS) {
    HamonTheme { MainScreen(PreviewFixtures.scannerState, setOf(PreviewFixtures.CONNECTED_BSSID),
        {}, {}, {}, {}, {}, initialDestination = destination) }
}
