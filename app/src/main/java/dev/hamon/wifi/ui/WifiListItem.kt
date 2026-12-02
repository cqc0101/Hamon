package dev.hamon.wifi.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hamon.wifi.domain.WifiNetworkInfo
import dev.hamon.wifi.domain.WifiProtocol

@Composable
fun WifiListItem(network: WifiNetworkInfo, isConnected: Boolean, modifier: Modifier = Modifier, vendor: String = "未知厂商",
    ageMillis: Long? = null, retained: Boolean = false) {
    val tier = signalTier(network.rssiDbm)
    val signalColor = if (!LocalHamonDark.current) when (tier) {
        SignalTier.STRONG -> Color(0xFF28764E)
        SignalTier.GOOD -> Color(0xFF796820)
        SignalTier.FAIR -> Color(0xFF9A5629)
        SignalTier.WEAK -> Color(0xFFAD3D47)
    } else when (tier) {
        SignalTier.STRONG -> Color(0xFF5CCB9A)
        SignalTier.GOOD -> Color(0xFFD0CC72)
        SignalTier.FAIR -> Color(0xFFE9A464)
        SignalTier.WEAK -> Color(0xFFE07D83)
    }
    Surface(
        modifier = modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp),
        color = if (isConnected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = .45f)
            else MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (isConnected) MaterialTheme.colorScheme.primary.copy(alpha = .65f)
            else MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.widthIn(min = 76.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.align(Alignment.End).semantics(mergeDescendants = true) {},
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    Text("${network.rssiDbm}", Modifier.alignByBaseline(), maxLines = 1,
                        color = signalColor, fontSize = 21.sp, lineHeight = 25.sp,
                        fontFamily = FontFamily.Monospace, fontWeight = FontWeight.SemiBold)
                    Text("dBm", Modifier.alignByBaseline(), maxLines = 1,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 10.sp, lineHeight = 12.sp)
                }
                Spacer(Modifier.height(5.dp))
                SignalBars(tier, signalColor)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (isConnected) Icon(Icons.Outlined.Wifi, "已连接", Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary)
                    Text(network.displaySsid, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold,
                        color = if (isConnected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
                }
                Text(network.bssid, maxLines = 1, fontFamily = FontFamily.Monospace, fontSize = 10.sp, lineHeight = 14.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(vendor, maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 10.sp, lineHeight = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text((ageMillis?.let { "${it / 1000}s 前" } ?: "观测时间未知") + if (retained) " · 待复测" else "",
                    fontSize = 9.sp, lineHeight = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SmallBadge(network.security.label, false)
                if (network.protocol != WifiProtocol.UNKNOWN) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        SmallBadge(network.protocol.label,
                            highlighted = network.protocol in setOf(WifiProtocol.WIFI_6, WifiProtocol.WIFI_6E, WifiProtocol.WIFI_7))
                        if (isConnected) SmallBadge("已连接", true)
                    }
                } else if (isConnected) SmallBadge("已连接", true)
            }
            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = RoundedCornerShape(7.dp)) {
                    Column(Modifier.padding(horizontal = 9.dp, vertical = 7.dp), horizontalAlignment = Alignment.End) {
                        Text("CH ${network.channel ?: "—"}", fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(network.bandwidth.label.replace(" ", ""), fontSize = 10.sp, lineHeight = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Text(network.band?.label ?: "未知频段", fontSize = 10.sp, lineHeight = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (network.isPsc) SmallBadge("PSC", false)
            }
        }
    }
}

@Composable
private fun SignalBars(tier: SignalTier, color: Color) {
    val bars by animateFloatAsState(tier.bars.toFloat(), tween(280), label = "信号强度")
    val track = MaterialTheme.colorScheme.outlineVariant
    Canvas(Modifier.size(32.dp, 15.dp).semantics { contentDescription = "信号${tier.description}，${tier.bars}档" }) {
        val gap = size.width * .08f
        val width = (size.width - gap * 3) / 4
        repeat(4) { index ->
            val height = size.height * (index + 1) / 4
            drawRoundRect(if (index + 1 <= bars + .1f) color else track,
                topLeft = Offset(index * (width + gap), size.height - height),
                size = Size(width, height), cornerRadius = CornerRadius(1.dp.toPx()))
        }
    }
}

@Composable
private fun SmallBadge(text: String, highlighted: Boolean) {
    Surface(color = if (highlighted) MaterialTheme.colorScheme.primary.copy(alpha = .12f)
        else MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(4.dp)) {
        Text(text, Modifier.padding(horizontal = 5.dp, vertical = 2.dp), fontSize = 9.sp, lineHeight = 12.sp,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Preview(name = "已连接 · Wi-Fi 7", widthDp = 400, showBackground = true)
@Composable
private fun ConnectedWifiItemPreview() {
    HamonTheme { Box(Modifier.padding(12.dp)) { WifiListItem(PreviewFixtures.networks.first(), true) } }
}

@Preview(name = "弱信号 · 隐藏 AP", widthDp = 360, showBackground = true)
@Composable
private fun HiddenWifiItemPreview() {
    HamonTheme { Box(Modifier.padding(12.dp)) { WifiListItem(PreviewFixtures.networks[4], false) } }
}
