package com.hdrstudio.app.ui.components

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hdrstudio.app.model.MainTab
import com.hdrstudio.app.ui.theme.Palette
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.shapes.Capsule

private data class BottomTab(val tab: MainTab, val label: String, val icon: ImageVector)

private val tabs = listOf(
    BottomTab(MainTab.EDIT, "修改", Icons.Rounded.Tune),
    BottomTab(MainTab.SETTINGS, "设置", Icons.Rounded.Settings),
    BottomTab(MainTab.ABOUT, "关于", Icons.Rounded.Info),
)

/**
 * A floating liquid-glass tab bar rendered with Kyant0's Backdrop library.
 * The page behind is drawn into a layer backdrop, so the bar can blur,
 * saturate and refract real content instead of faking a glass gradient.
 */
@Composable
fun GlassBottomBar(
    backdrop: Backdrop,
    selectedTab: MainTab,
    onSelect: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnSelect by rememberUpdatedState(onSelect)
    Row(
        modifier
            .navigationBarsPadding()
            .padding(start = 18.dp, end = 18.dp, bottom = 10.dp)
            .fillMaxWidth()
            .height(68.dp)
            .drawBackdrop(
                backdrop = backdrop,
                shape = { Capsule() },
                effects = {
                    vibrancy()
                    if (Build.VERSION.SDK_INT >= 31) blur(10.dp.toPx())
                    if (Build.VERSION.SDK_INT >= 33) {
                        lens(
                            refractionHeight = 18.dp.toPx(),
                            refractionAmount = 26.dp.toPx(),
                            chromaticAberration = true,
                        )
                    }
                },
                onDrawSurface = {
                    drawRect(Color.White.copy(alpha = 0.44f))
                },
            )
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.90f), Color.White.copy(alpha = 0.28f))
                ),
                shape = Capsule(),
            )
            .padding(6.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val width = size.width.toFloat()
                    if (width > 0f) {
                        fun indexAt(x: Float): Int =
                            ((x / width) * tabs.size).toInt().coerceIn(0, tabs.lastIndex)
                        var lastIndex = indexAt(down.position.x)
                        currentOnSelect(tabs[lastIndex].tab)
                        down.consume()
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) {
                                change.consume()
                                break
                            }
                            val index = indexAt(change.position.x)
                            if (index != lastIndex) {
                                lastIndex = index
                                currentOnSelect(tabs[index].tab)
                            }
                            change.consume()
                        }
                    }
                }
            },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        tabs.forEach { item ->
            val selected = item.tab == selectedTab
            val indicator by animateColorAsState(
                targetValue = if (selected) Color.White.copy(alpha = 0.72f) else Color.Transparent,
                animationSpec = spring(stiffness = 600f, dampingRatio = 0.8f),
                label = "tab-indicator",
            )
            val iconColor by animateColorAsState(
                targetValue = if (selected) Palette.DeepBlue else Palette.Muted,
                label = "tab-icon",
            )
            val labelColor by animateColorAsState(
                targetValue = if (selected) Palette.Ink else Palette.Muted,
                label = "tab-label",
            )
            val scale by animateFloatAsState(
                targetValue = if (selected) 1f else 0.92f,
                animationSpec = spring(stiffness = 500f, dampingRatio = 0.72f),
                label = "tab-scale",
            )
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(Capsule())
                    .background(indicator)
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
                        .size(30.dp)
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
