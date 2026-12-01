package dev.hamon.wifi.ui

import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.roundToInt

/** Original backdrop compositor: cropped scene, blur, a moving magnifying lens and edge lights. */
@Composable
fun PrismNavigationBar(scene: GraphicsLayer, selected: MainDestination,
    onSelect: (MainDestination) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val dark = LocalHamonDark.current
    val frosted = rememberGraphicsLayer()
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val blur = remember(density) { BlurEffect(with(density) { 18.dp.toPx() }, with(density) { 18.dp.toPx() }, TileMode.Clamp) }
    var origin by remember { mutableStateOf(Offset.Zero) }
    val tabs = MainDestination.entries
    val selectTab by rememberUpdatedState(onSelect)
    val settled = remember { Animatable(selected.ordinal.toFloat()) }
    var dragPosition by remember { mutableStateOf<Float?>(null) }
    var releasePosition by remember { mutableStateOf<Float?>(null) }
    val dragging = dragPosition != null
    LaunchedEffect(selected, dragging) {
        if (!dragging) {
            releasePosition?.let { settled.snapTo(it) }
            releasePosition = null
            settled.animateTo(selected.ordinal.toFloat(), spring(dampingRatio = .62f, stiffness = 410f))
        }
    }
    val lift by animateFloatAsState(
        if (dragging) 1f else 0f, spring(dampingRatio = .58f, stiffness = 460f), label = "玻璃透镜形变"
    )
    val shape = RoundedCornerShape(29.dp)
    Box(modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp)) {
        Box(Modifier.fillMaxWidth().height(76.dp)
            .shadow(18.dp, shape, ambientColor = Color.Black.copy(alpha = .28f), spotColor = Color.Black.copy(alpha = .32f))
            .clip(shape)
            .onGloballyPositioned { origin = it.positionInRoot() }
            .testTag("prism_navigation")
            .pointerInput(tabs, rtl) {
                fun positionAt(x: Float): Float {
                    val inset = 6.dp.toPx()
                    val cellWidth = (size.width - 2 * inset) / tabs.size
                    if (cellWidth <= 0f) return 0f
                    val physical = ((x - inset) / cellWidth - .5f)
                        .coerceIn(0f, tabs.lastIndex.toFloat())
                    return if (rtl) tabs.lastIndex - physical else physical
                }
                fun finishDrag(commit: Boolean) {
                    val position = dragPosition ?: return
                    releasePosition = position
                    dragPosition = null
                    if (commit) selectTab(tabs[position.roundToInt()])
                }
                detectHorizontalDragGestures(
                    onDragStart = { dragPosition = positionAt(it.x) },
                    onHorizontalDrag = { change, _ -> dragPosition = positionAt(change.position.x) },
                    onDragEnd = { finishDrag(commit = true) },
                    onDragCancel = { finishDrag(commit = false) },
                )
            }) {
            Canvas(Modifier.matchParentSize()) {
                frosted.record {
                    withTransform({ translate(-origin.x, -origin.y) }) { drawLayer(scene) }
                }
                if (Build.VERSION.SDK_INT >= 31) frosted.renderEffect = blur
                drawLayer(frosted)
                val tintAlpha = if (Build.VERSION.SDK_INT < 31) .94f else if (dark) .72f else .80f
                drawRect(colors.surface.copy(alpha = tintAlpha))
                drawRect(Brush.linearGradient(listOf(Color.White.copy(alpha = if (dark) .08f else .38f),
                    colors.primary.copy(alpha = .07f), colors.background.copy(alpha = .12f))))
                val gap = 6.dp.toPx()
                if (size.width <= gap * 2) return@Canvas
                val cell = (size.width - gap * 2) / tabs.size
                val raised = lift.coerceIn(-.15f, 1.15f)
                val position = dragPosition ?: releasePosition ?: settled.value
                val physicalPosition = if (rtl) tabs.lastIndex - position else position
                val lensWidth = cell * (1f + .23f * raised)
                val lensLeft = (gap + (physicalPosition + .5f) * cell - lensWidth / 2)
                    .coerceIn(1.dp.toPx(), size.width - lensWidth - 1.dp.toPx())
                val lensTop = (6f - 4f * raised).dp.toPx()
                val lensHeight = size.height - lensTop * 2
                val radius = CornerRadius((23f + 12f * raised).dp.toPx())
                val lensPath = Path().apply { addRoundRect(RoundRect(lensLeft, lensTop,
                    lensLeft + lensWidth, lensTop + lensHeight, radius.x, radius.y)) }
                clipPath(lensPath) {
                    withTransform({
                        scale(1.045f + .12f * raised, 1.08f + .14f * raised,
                            Offset(lensLeft + lensWidth / 2, size.height / 2))
                    }) { drawLayer(frosted) }
                    drawRect(colors.primary.copy(alpha = if (dark) .18f else .12f))
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(alpha = if (dark) .13f else .46f), Color.Transparent)))
                }
                drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = if (dark) .33f else .72f),
                    colors.primary.copy(alpha = .10f), Color.White.copy(alpha = .06f))),
                    Offset(lensLeft, lensTop), Size(lensWidth, lensHeight), radius,
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
                drawRoundRect(Brush.linearGradient(listOf(Color.White.copy(alpha = if (dark) .24f else .75f),
                    colors.primary.copy(alpha = .16f), Color.White.copy(alpha = .06f))),
                    cornerRadius = CornerRadius(29.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(1.dp.toPx()))
            }
            Row(Modifier.fillMaxSize().padding(horizontal = 6.dp)) {
                tabs.forEach { item ->
                    val active = selected == item
                    val highlighted = dragPosition?.let { abs(it - item.ordinal) <= .55f } ?: active
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val scale by animateFloatAsState(if (pressed) .92f else 1f, spring(stiffness = 550f), label = "导航按压")
                    val icon = when (item) {
                        MainDestination.ACCESS_POINTS -> Icons.Outlined.Wifi
                        MainDestination.SPECTRUM -> Icons.Outlined.GraphicEq
                        MainDestination.ANALYSIS -> Icons.Outlined.Insights
                        MainDestination.SETTINGS -> Icons.Outlined.Settings
                    }
                    val label = when (item) {
                        MainDestination.ACCESS_POINTS -> "AP 列表"
                        MainDestination.SPECTRUM -> "频谱"
                        MainDestination.ANALYSIS -> "分析"
                        MainDestination.SETTINGS -> "设置"
                    }
                    val tag = when (item) {
                        MainDestination.ACCESS_POINTS -> "nav_list"
                        MainDestination.SPECTRUM -> "nav_graph"
                        MainDestination.ANALYSIS -> "nav_analysis"
                        MainDestination.SETTINGS -> "nav_settings"
                    }
                    Column(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(23.dp))
                        .selectable(active, interactionSource = interaction, indication = null, role = Role.Tab,
                            onClick = { onSelect(item) }).testTag(tag).graphicsLayer { scaleX = scale; scaleY = scale },
                        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(icon, null, Modifier.size(21.dp), tint = if (highlighted) colors.primary else colors.onSurfaceVariant)
                        Spacer(Modifier.height(4.dp))
                        Text(label, fontSize = 10.sp, lineHeight = 13.sp,
                            fontWeight = if (highlighted) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (highlighted) colors.primary else colors.onSurfaceVariant)
                    }
                }
            }
        }
    }
}
