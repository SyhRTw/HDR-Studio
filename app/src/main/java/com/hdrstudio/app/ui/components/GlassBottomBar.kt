package com.hdrstudio.app.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.hdrstudio.app.model.MainTab
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.Capsule
import kotlin.math.abs
import kotlin.math.roundToInt

private data class BottomTab(val tab: MainTab, val label: String, val icon: ImageVector)

private val tabs = listOf(
    BottomTab(MainTab.EDIT, "修改", Icons.Rounded.Tune),
    BottomTab(MainTab.SETTINGS, "设置", Icons.Rounded.Settings),
    BottomTab(MainTab.ABOUT, "关于", Icons.Rounded.Info),
)

private val BarAccent = Color(0xFF36CDBA)
private val BarIconIdle = Color(0xFFF4F7FA)
private val BarLabelIdle = Color(0x99F4F7FA)
private val BarSurface = Color(0xFF070A0E)

/**
 * Dark liquid-glass tab bar. It mirrors the reference video: a black capsule,
 * a floating glass thumb with a chromatic rim, teal active icon/label, and a
 * thumb that chases the finger on horizontal drags with a spring and stretches
 * like a liquid while it is in motion.
 */
@Composable
fun GlassBottomBar(
    backdrop: Backdrop,
    selectedTab: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    var fingerX by remember { mutableStateOf<Float?>(null) }
    var dragging by remember { mutableStateOf(false) }

    Box(
        modifier
            .navigationBarsPadding()
            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
            .fillMaxWidth()
            .height(68.dp)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    vibrancy()
                    if (Build.VERSION.SDK_INT >= 31) blur(12.dp.toPx())
                    if (Build.VERSION.SDK_INT >= 33) {
                        lens(
                            refractionHeight = 14.dp.toPx(),
                            refractionAmount = 22.dp.toPx(),
                            chromaticAberration = true,
                        )
                    }
                },
                onDrawSurface = {
                    drawRect(BarSurface.copy(alpha = 0.90f))
                    drawRect(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(alpha = 0.055f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.20f),
                            ),
                        ),
                    )
                },
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.26f), Color.White.copy(alpha = 0.055f)),
                ),
                shape = Capsule(),
            )
            .padding(6.dp),
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val width = size.width.toFloat()
                        if (width <= 0f) return@awaitEachGesture
                        val slop = viewConfiguration.touchSlop
                        fun indexAt(x: Float): Int =
                            ((x / width) * tabs.size).toInt().coerceIn(0, tabs.lastIndex)

                        var lastIndex = indexAt(down.position.x)
                        currentOnSelect(tabs[lastIndex].tab)
                        dragging = false
                        fingerX = null
                        down.consume()
                        try {
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    change.consume()
                                    break
                                }
                                if (!dragging && abs(change.position.x - down.position.x) > slop) {
                                    dragging = true
                                }
                                if (dragging) {
                                    fingerX = change.position.x.coerceIn(0f, width)
                                    val index = indexAt(change.position.x)
                                    if (index != lastIndex) {
                                        lastIndex = index
                                        currentOnSelect(tabs[index].tab)
                                    }
                                }
                                change.consume()
                            }
                        } finally {
                            dragging = false
                            fingerX = null
                        }
                    }
                },
        ) {
            val density = LocalDensity.current
            val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
            val heightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
            val tabWidth = widthPx / tabs.size
            val horizontalMargin = with(density) { 2.dp.toPx() }
            val verticalMargin = with(density) { 4.dp.toPx() }
            val minBubbleHeight = with(density) { 24.dp.toPx() }
            val selectedIndex = tabs.indexOfFirst { it.tab == selectedTab }.coerceAtLeast(0)
            val selectionCenter = (selectedIndex + 0.5f) * tabWidth
            val targetCenter = if (dragging && fingerX != null) {
                fingerX!!.coerceIn(0f, widthPx)
            } else {
                selectionCenter
            }

            val bubbleCenter = remember { Animatable(0f) }
            var initialized by remember { mutableStateOf(false) }
            LaunchedEffect(targetCenter, widthPx, dragging) {
                if (!initialized) {
                    bubbleCenter.snapTo(targetCenter)
                    initialized = true
                } else {
                    bubbleCenter.animateTo(
                        targetValue = targetCenter,
                        animationSpec = if (dragging) {
                            spring(dampingRatio = 0.86f, stiffness = 1100f)
                        } else {
                            spring(dampingRatio = 0.74f, stiffness = 280f)
                        },
                    )
                }
            }

            val center = bubbleCenter.value
            val baseWidth = tabWidth * 0.70f
            val grabStretch = if (dragging) tabWidth * 0.20f else 0f
            val stretch = (abs(center - targetCenter) * 0.85f + grabStretch)
                .coerceAtMost(tabWidth * 1.25f)
            val bubbleWidth = (baseWidth + stretch).coerceAtMost((widthPx - horizontalMargin).coerceAtLeast(1f))
            val bubbleHeight = (heightPx - verticalMargin).coerceAtLeast(minBubbleHeight)
            val bubbleLeft = (center - bubbleWidth / 2f).coerceIn(0f, (widthPx - bubbleWidth).coerceAtLeast(0f))
            val bubbleTop = (heightPx - bubbleHeight) / 2f

            if (initialized) {
                Box(
                    Modifier
                        .offset { IntOffset(bubbleLeft.roundToInt(), bubbleTop.roundToInt()) }
                        .width(with(density) { bubbleWidth.toDp() })
                        .height(with(density) { bubbleHeight.toDp() })
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = { Capsule() },
                            effects = {
                                vibrancy()
                                if (Build.VERSION.SDK_INT >= 31) blur(3.dp.toPx())
                                if (Build.VERSION.SDK_INT >= 33) {
                                    lens(
                                        refractionHeight = 12.dp.toPx(),
                                        refractionAmount = 22.dp.toPx(),
                                        chromaticAberration = true,
                                    )
                                }
                            },
                            onDrawSurface = {
                                drawRect(Color(0xFF0D1116).copy(alpha = 0.30f))
                                drawRect(
                                    Brush.verticalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.18f),
                                            Color.White.copy(alpha = 0.025f),
                                            Color.White.copy(alpha = 0.075f),
                                        ),
                                    ),
                                )
                            },
                        )
                        .border(
                            width = 1.dp,
                            brush = Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.62f),
                                    Color(0x5538D8FF),
                                    Color.White.copy(alpha = 0.20f),
                                    Color(0x44FFC36A),
                                    Color.White.copy(alpha = 0.46f),
                                ),
                            ),
                            shape = Capsule(),
                        ),
                )
            }

            Row(
                Modifier.matchParentSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { item ->
                    val selected = item.tab == selectedTab
                    val iconColor by animateColorAsState(
                        targetValue = if (selected) BarAccent else BarIconIdle,
                        animationSpec = spring(stiffness = 600f, dampingRatio = 0.8f),
                        label = "tab-icon",
                    )
                    val labelColor by animateColorAsState(
                        targetValue = if (selected) BarAccent else BarLabelIdle,
                        animationSpec = spring(stiffness = 600f, dampingRatio = 0.8f),
                        label = "tab-label",
                    )
                    val scale by animateFloatAsState(
                        targetValue = if (selected) 1.04f else 0.94f,
                        animationSpec = spring(stiffness = 500f, dampingRatio = 0.72f),
                        label = "tab-scale",
                    )
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .semantics(mergeDescendants = true) {
                                this.selected = selected
                                role = Role.Tab
                                onClick(label = "切换到${item.label}") {
                                    onSelect(item.tab)
                                    true
                                }
                            },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            Modifier
                                .size(28.dp)
                                .graphicsLayer { scaleX = scale; scaleY = scale }
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(item.icon, contentDescription = null, tint = iconColor, modifier = Modifier.size(21.dp))
                        }
                        Spacer(Modifier.height(1.dp))
                        Text(
                            item.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = labelColor,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}
