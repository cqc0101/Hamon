package dev.hamon.wifi.ui

import android.os.SystemClock
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.hamon.wifi.data.PermissionStatus
import dev.hamon.wifi.data.ScanPhase
import dev.hamon.wifi.data.WifiScannerState
import dev.hamon.wifi.domain.WifiNetworkInfo
import dev.hamon.wifi.domain.WifiSecurity
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

@Composable
fun HamonTheme(content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) darkColorScheme(
        primary = Color(0xFF85D6CA), secondary = Color(0xFFB0CCC6)
    ) else lightColorScheme(
        primary = Color(0xFF006B60), secondary = Color(0xFF4A635F),
        background = Color(0xFFF5FAF8), surface = Color(0xFFF5FAF8)
    )
    MaterialTheme(colorScheme = colors, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HamonScreen(
    state: WifiScannerState,
    onRequestPermissions: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onOpenLocationSettings: () -> Unit,
    onOpenWifiSettings: () -> Unit,
    onScan: () -> Unit
) {
    var elapsedMillis by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                elapsedMillis = SystemClock.elapsedRealtime()
                delay(1_000)
            }
        }
    }
    val waitSeconds = state.nextRequestElapsedRealtimeMillis?.let {
        ((it - elapsedMillis + 999) / 1000).coerceAtLeast(0)
    } ?: 0
    Scaffold(topBar = {
        TopAppBar(title = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Wifi, contentDescription = null)
                Text("Hamon")
            }
        }, actions = {
            TextButton(onClick = onOpenAppSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = "应用设置")
            }
        })
    }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("无线，清晰可见", style = MaterialTheme.typography.headlineMedium)
                    Text("附近接入点 · ${state.networks.size} 个 BSSID",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            item {
                Card(Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(state.message, style = MaterialTheme.typography.titleSmall)
                        Text("精确位置：${state.access.fineLocation.label()} · 系统定位：${if (state.access.locationEnabled) "开启" else "关闭"}",
                            style = MaterialTheme.typography.bodySmall)
                        Text("附近 Wi-Fi 设备：${state.access.nearbyWifiDevices.label()}",
                            style = MaterialTheme.typography.bodySmall)
                        Text("扫描始终需要精确位置与系统定位开关。附近设备授权不能替代它们。",
                            style = MaterialTheme.typography.bodySmall)
                        if (state.access.fineLocation != PermissionStatus.GRANTED ||
                            state.access.nearbyWifiDevices == PermissionStatus.DENIED) {
                            Button(onClick = onRequestPermissions) { Text("授权访问") }
                            TextButton(onClick = onOpenAppSettings) { Text("已拒绝或仅授予大致位置？前往设置") }
                        }
                        if (!state.access.locationEnabled) {
                            OutlinedButton(onClick = onOpenLocationSettings) { Text("开启系统定位") }
                        }
                        if (!state.access.wifiEnabled) {
                            OutlinedButton(onClick = onOpenWifiSettings) { Text("打开 Wi-Fi 设置") }
                        }
                        if (state.phase == ScanPhase.SCANNING) {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        Button(onClick = onScan, enabled = state.access.canScan &&
                            state.phase != ScanPhase.SCANNING && waitSeconds == 0L) {
                            Icon(Icons.Rounded.Refresh, contentDescription = null, Modifier.size(18.dp))
                            Spacer(Modifier.size(8.dp))
                            Text(if (waitSeconds > 0) "${waitSeconds} 秒后可请求" else "请求扫描")
                        }
                    }
                }
            }
            if (state.networks.isEmpty()) {
                item {
                    Text("暂无扫描结果。授权后请开启 Wi-Fi 与系统定位；扫描范围取决于手机硬件及地区限制。",
                        modifier = Modifier.padding(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(state.networks, key = { it.bssid.lowercase(java.util.Locale.ROOT) }) { network ->
                NetworkCard(network, elapsedMillis)
            }
            item {
                Text("仅在前台请求扫描 · 自动间隔 35 秒\n系统可能节流或返回缓存；时间以接入点最后观测为准。",
                    Modifier.padding(24.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun NetworkCard(network: WifiNetworkInfo, elapsedMillis: Long) {
    val age = network.ageMillis(elapsedMillis * 1000)
    val timestamp = network.lastUpdatedAt?.atZone(ZoneId.systemDefault())
        ?.format(DateTimeFormatter.ofPattern("HH:mm:ss")) ?: "未知"
    Card(Modifier.fillMaxWidth().padding(horizontal = 20.dp), shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Rounded.Wifi, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text(network.displaySsid, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text("${network.rssiDbm} dBm", style = MaterialTheme.typography.labelLarge)
            }
            Text(network.bssid, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${network.band?.label ?: "未知频段"} · 信道 ${network.channel ?: "未知"}${if (network.isPsc) " · PSC" else ""}",
                style = MaterialTheme.typography.bodyMedium)
            Text("${network.primaryFrequencyMhz} MHz · ${network.bandwidth.label} · ${network.protocol.label}",
                style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Icon(if (network.security == WifiSecurity.OPEN || network.security == WifiSecurity.OWE_TRANSITION)
                    Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                    contentDescription = null, Modifier.size(16.dp))
                Text(network.security.label, style = MaterialTheme.typography.bodySmall)
            }
            if (network.frequencyRanges.isNotEmpty()) {
                Text("名义边界：" + network.frequencyRanges.joinToString(" + ") {
                    "${it.lowerMhz.toInt()}–${it.upperMhz.toInt()} MHz"
                }, style = MaterialTheme.typography.bodySmall)
            }
            HorizontalDivider()
            Text("最后观测 $timestamp · ${age?.let { "${it / 1000} 秒前" } ?: "时间不可用"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun PermissionStatus.label(): String = when (this) {
    PermissionStatus.GRANTED -> "已授权"
    PermissionStatus.DENIED -> "未授权"
    PermissionStatus.NOT_APPLICABLE -> "此系统无需"
}
