package dev.hamon.wifi.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hamon.wifi.domain.*

@Composable
fun ChannelAnalysisScreen(networks: List<WifiNetworkInfo>, initialBand: WifiBand,
    connectedBssids: Set<String>, nowElapsedMicros: Long) {
    var band by rememberSaveable(initialBand) { mutableStateOf(initialBand) }
    var width by rememberSaveable(band) { mutableIntStateOf(20) }
    var dfs by rememberSaveable { mutableStateOf(false) }
    val widths = when (band) {
        WifiBand.GHZ_2_4 -> listOf(20)
        WifiBand.GHZ_5 -> listOf(20, 40, 80, 160)
        WifiBand.GHZ_6 -> listOf(20, 40, 80, 160, 320)
    }
    val analysis = remember(networks, band, width, connectedBssids, dfs, nowElapsedMicros / 5_000_000) {
        ChannelAnalyzer.analyze(networks, band, width, nowElapsedMicros, connectedBssids, dfs)
    }
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp), contentPadding = PaddingValues(bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { WifiBand.entries.forEach { value ->
                FilterChip(band == value, { band = value }, label = { Text(value.label, fontSize = 11.sp) })
            } }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                widths.forEach { value -> FilterChip(width == value, { width = value }, label = { Text("$value MHz", fontSize = 10.sp) }) }
            }
            if (band == WifiBand.GHZ_5) Row {
                Checkbox(dfs, { dfs = it }); Text("包含 DFS 候选", Modifier.padding(top = 12.dp), fontSize = 11.sp)
            }
            Text("基于全量扫描，排除当前已连接 BSSID；搜索不改变分析样本。",
                fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item {
            Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = .35f)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("最佳信道参考", style = MaterialTheme.typography.titleSmall)
                    Text(when {
                        analysis.candidates.isEmpty() -> "当前带宽无候选，请调整带宽或 DFS 范围"
                        analysis.samples == 0 -> "暂无近期外部样本，保留候选信道"
                        analysis.unknownWidthSamples > 0 -> "带宽中心未知，显示主信道重叠参考"
                        analysis.freshSamples < analysis.samples -> "观测时间不完整，保留重叠估算参考"
                        else -> analysis.recommendations.joinToString("   /   ") { "CH ${it.plan.primary}" }
                    }, color = MaterialTheme.colorScheme.primary)
                    Text("${analysis.samples} 个样本 · ${analysis.freshSamples} 个新鲜样本 · 忽略 ${analysis.ignoredStale} 个过期样本",
                        fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (analysis.unknownWidthSamples > 0) Text("部分 AP 缺少宽信道中心，仅显示重叠下界。", fontSize = 10.sp)
                    Text("指数 0–100 为 RSSI 加权重叠估算，不是实际利用率。候选需以路由器当地允许的信道为准。",
                        fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(analysis.candidates, key = { "${it.plan.primary}:${it.plan.centerMhz}" }) { assessment ->
            Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surface) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("CH ${assessment.plan.primary}${if (assessment.plan.dfs) " · DFS" else ""}",
                            fontFamily = FontFamily.Monospace, fontSize = 12.sp)
                        Text("${assessment.congestion} / 100 · ${assessment.overlappingAps} AP", fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LinearProgressIndicator(progress = { assessment.congestion / 100f }, modifier = Modifier.fillMaxWidth())
                    Text("中心 ${assessment.plan.centerMhz} MHz · ${assessment.plan.widthMhz} MHz", fontSize = 10.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { Spacer(Modifier.height(8.dp)) }
    }
}

@Preview(widthDp = 412, heightDp = 800)
@Composable
private fun AnalysisPreview() {
    HamonTheme { ChannelAnalysisScreen(PreviewFixtures.networks, WifiBand.GHZ_2_4, emptySet(), 15_000_000) }
}
