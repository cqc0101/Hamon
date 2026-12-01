package dev.hamon.wifi.ui

import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.hamon.wifi.domain.WifiNetworkInfo
import kotlin.math.max

private val spectrumPalette = listOf(
    Color(0xFF7ABCE3), Color(0xFF9DABD8), Color(0xFF64C3BA),
    Color(0xFFCEAD79), Color(0xFFBD99CA), Color(0xFF8BBE90), Color(0xFFD58D9D)
)
private val lightSpectrumPalette = listOf(Color(0xFF246A94), Color(0xFF634C94), Color(0xFF287A65),
    Color(0xFF856226), Color(0xFF814B8D), Color(0xFF56743D), Color(0xFF9C4864))
fun spectrumColor(bssid: String, dark: Boolean = true): Color {
    val palette = if (dark) spectrumPalette else lightSpectrumPalette
    return palette[(bssid.lowercase(java.util.Locale.ROOT).hashCode() ushr 1) % palette.size]
}

/** Original scan-derived envelopes. Frequency spacing stays physical, including channel 14. */
@Composable
fun ChannelGraphCanvas(
    networks: List<WifiNetworkInfo>, band: GraphBand,
    modifier: Modifier = Modifier, connectedBssids: Set<String> = emptySet()
) {
    val envelopes = remember(networks, band) { spectrumEnvelopes(networks, band) }
    val colors = MaterialTheme.colorScheme
    val dark = LocalHamonDark.current
    val density = LocalDensity.current
    val textPaint = remember(density) {
        TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 10.sp.toPx() }
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
    }
    val axisPaint = remember(density) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = with(density) { 9.sp.toPx() }
            typeface = Typeface.create("monospace", Typeface.NORMAL)
        }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val graphWidth = maxOf(maxWidth, band.minimumWidthDp.dp)
        Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
            Canvas(Modifier.width(graphWidth).height(340.dp).testTag("channel_graph")
                .semantics { contentDescription = "${band.label}，信道 ${band.channelRange.first} 至 ${band.channelRange.last}，-100 至 -30 dBm，${envelopes.map { it.network.bssid }.distinct().size} 个 AP" }) {
                val left = 44.dp.toPx()
                val top = 30.dp.toPx()
                val right = size.width - 18.dp.toPx()
                val bottom = size.height - 35.dp.toPx()
                val plotWidth = right - left
                val plotHeight = bottom - top
                fun x(frequency: Float) = left + band.frequencyFraction(frequency) * plotWidth
                fun y(rssi: Int) = bottom - rssiFraction(rssi) * plotHeight
                axisPaint.color = colors.onSurfaceVariant.toArgb()
                axisPaint.style = Paint.Style.FILL
                drawRect(colors.surface)
                for (rssi in -100..-30 step 10) {
                    val ordinate = y(rssi)
                    drawLine(colors.outlineVariant.copy(alpha = colors.outlineVariant.alpha * .6f), Offset(left, ordinate), Offset(right, ordinate), 1.dp.toPx())
                    axisPaint.textAlign = Paint.Align.RIGHT
                    drawContext.canvas.nativeCanvas.drawText("$rssi", left - 7.dp.toPx(), ordinate + 3.dp.toPx(), axisPaint)
                }
                axisPaint.textAlign = Paint.Align.LEFT
                drawContext.canvas.nativeCanvas.drawText("dBm", 7.dp.toPx(), 15.dp.toPx(), axisPaint)
                band.ticks.forEach { channel ->
                    val abscissa = x(band.tickFrequency(channel).toFloat())
                    val psc = band == GraphBand.GHZ_6 && dev.hamon.wifi.domain.WifiFrequencyUtils.is6GhzPsc(band.tickFrequency(channel))
                    axisPaint.color = (if (psc) colors.primary else colors.onSurfaceVariant).toArgb()
                    drawLine(colors.outlineVariant.copy(alpha = colors.outlineVariant.alpha * .3f), Offset(abscissa, top), Offset(abscissa, bottom), 1.dp.toPx())
                    drawLine(colors.outline, Offset(abscissa, bottom), Offset(abscissa, bottom + 4.dp.toPx()), 1.dp.toPx())
                    axisPaint.textAlign = Paint.Align.CENTER
                    drawContext.canvas.nativeCanvas.drawText("$channel", abscissa, bottom + 17.dp.toPx(), axisPaint)
                    if (psc) drawCircle(colors.primary, 1.5.dp.toPx(), Offset(abscissa, bottom + 24.dp.toPx()))
                }
                val ordered = envelopes.sortedBy { it.network.rssiDbm }
                clipRect(left, top, right, bottom) {
                    ordered.forEach { envelope ->
                        val start = x(envelope.range.lowerMhz.toFloat())
                        val end = x(envelope.range.upperMhz.toFloat())
                        val center = (start + end) / 2
                        val peak = y(envelope.network.rssiDbm)
                        val connected = connectedBssids.any { it.equals(envelope.network.bssid, true) }
                        val color = spectrumColor(envelope.network.bssid, dark)
                        val curve = Path().apply {
                            moveTo(start, bottom)
                            quadraticTo((start + center) / 2, peak, center, peak)
                            quadraticTo((center + end) / 2, peak, end, bottom)
                        }
                        val fill = Path().apply { addPath(curve); close() }
                        drawPath(fill, Brush.verticalGradient(
                            listOf(color.copy(alpha = if (connected) .32f else .20f), color.copy(alpha = .015f)),
                            startY = peak, endY = max(bottom, peak + 1f)))
                        drawPath(curve, color.copy(alpha = if (connected) 1f else .8f),
                            style = Stroke(if (connected) 2.4.dp.toPx() else 1.4.dp.toPx(),
                                pathEffect = if (envelope.primaryOnly) PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 3.dp.toPx())) else null))
                    }
                }
                // Outlined labels are placed after all curves; strong / connected APs have priority.
                val priority = envelopes.sortedWith(compareByDescending<SpectrumEnvelope> { envelope ->
                    connectedBssids.any { it.equals(envelope.network.bssid, true) }
                }.thenByDescending { it.network.rssiDbm })
                val labelsByKey = priority.associate { envelope ->
                    val cleanSsid = envelope.network.displaySsid.replace('\n', ' ').replace('\r', ' ')
                    envelope.key to TextUtils.ellipsize(cleanSsid, textPaint, 115.dp.toPx(), TextUtils.TruncateAt.END).toString()
                }
                val labels = priority.map { envelope ->
                    SpectrumLabel(envelope.key, x(envelope.centerMhz).coerceIn(left, right), y(envelope.network.rssiDbm),
                        max(textPaint.measureText(labelsByKey.getValue(envelope.key)), 1f),
                        textPaint.fontMetrics.descent - textPaint.fontMetrics.ascent)
                }
                val placements = placeSpectrumLabels(labels, LabelBounds(left + 2, top + 2, plotWidth - 4, plotHeight - 4))
                val envelopeByKey = priority.associateBy { it.key }
                placements.forEach { placed ->
                    val envelope = envelopeByKey.getValue(placed.label.key)
                    val color = spectrumColor(envelope.network.bssid, dark)
                    val bounds = placed.bounds
                    val labelAnchor = Offset(bounds.left + bounds.width / 2, bounds.bottom)
                    drawLine(color.copy(alpha = .35f), labelAnchor,
                        Offset(placed.label.peakX, placed.label.peakY), .7.dp.toPx())
                    val baseline = bounds.top - textPaint.fontMetrics.ascent
                    textPaint.textAlign = Paint.Align.LEFT
                    textPaint.style = Paint.Style.STROKE
                    textPaint.strokeWidth = 3.dp.toPx()
                    textPaint.strokeJoin = Paint.Join.ROUND
                    textPaint.color = colors.surface.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(labelsByKey.getValue(placed.label.key), bounds.left, baseline, textPaint)
                    textPaint.style = Paint.Style.FILL
                    textPaint.color = color.toArgb()
                    drawContext.canvas.nativeCanvas.drawText(labelsByKey.getValue(placed.label.key), bounds.left, baseline, textPaint)
                }
            }
        }
    }
}

@Preview(name = "2.4 GHz · 重叠信道", widthDp = 460, heightDp = 380)
@Composable
private fun Graph24Preview() {
    HamonTheme { Column { Text("2.4 GHz / 扫描信号包络", Modifier.padding(12.dp));
        ChannelGraphCanvas(PreviewFixtures.networks, GraphBand.GHZ_2_4) } }
}

@Preview(name = "5 GHz · 80 / 160 MHz", widthDp = 840, heightDp = 380)
@Composable
private fun Graph5Preview() {
    HamonTheme { ChannelGraphCanvas(PreviewFixtures.networks, GraphBand.GHZ_5,
        connectedBssids = setOf(PreviewFixtures.CONNECTED_BSSID)) }
}

@Preview(name = "6 GHz · PSC / 320 MHz", widthDp = 1000, heightDp = 380)
@Composable
private fun Graph6Preview() {
    HamonTheme { ChannelGraphCanvas(PreviewFixtures.networks + PreviewFixtures.networks.last().copy(
        bssid = "A2:10:20:30:40:09", ssid = "Hamon Wi-Fi 7", primaryFrequencyMhz = 6115,
        bandwidth = dev.hamon.wifi.domain.ChannelBandwidth.MHZ_320, centerFrequency0Mhz = 6105), GraphBand.GHZ_6) }
}
