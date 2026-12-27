package com.hdrstudio.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.automirrored.rounded.Label
import androidx.compose.material.icons.rounded.Monitor
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hdrstudio.app.FileNames
import com.hdrstudio.app.HdrStudioViewModel
import com.hdrstudio.app.HdrUiState
import com.hdrstudio.app.model.APP_VERSION
import com.hdrstudio.app.model.MetadataOptions
import com.hdrstudio.app.model.SubScreen
import com.hdrstudio.app.ui.components.FooterNote
import com.hdrstudio.app.ui.components.GlassCard
import com.hdrstudio.app.ui.components.HdrSwitch
import com.hdrstudio.app.ui.components.HdrTopBar
import com.hdrstudio.app.ui.components.SettingRow
import com.hdrstudio.app.ui.components.ThinDivider
import com.hdrstudio.app.ui.theme.Palette
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(state: HdrUiState, vm: HdrStudioViewModel) {
    var showPrefixDialog by rememberSaveable { mutableStateOf(false) }
    val options = state.metadataOptions
    val profile = state.deviceProfile
    val labels = profile?.supportedHdrTypeLabels ?: emptyList()
    val optionsSummary = if (options.preserveMetadata) {
        listOfNotNull(
            "时间".takeIf { options.preserveTime },
            "位置".takeIf { options.preserveLocation },
            "拍摄参数".takeIf { options.preserveCamera },
        ).joinToString(" · ").ifBlank { "仅图像描述" }
    } else "已关闭：不保留源 EXIF / XMP"

    Column(Modifier.fillMaxSize()) {
        HdrTopBar(
            eyebrow = "HDR STUDIO",
            title = "设置",
            subtitle = "ICC、元信息、HDR 标签与设备能力",
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, bottom = 130.dp),
        ) {
            ComparePromo(state) { vm.openSubScreen(SubScreen.COMPARE) }
            Spacer(Modifier.height(20.dp))
            SectionLabel("图像与元信息")
            Spacer(Modifier.height(8.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                Column {
                    SettingRow(
                        icon = Icons.Rounded.Palette,
                        tint = Palette.Blue,
                        iconBackground = Palette.BlueSoft,
                        title = "ICC 配置",
                        subtitle = "输出色彩配置：${state.iccConfig.summary()}",
                        onClick = { vm.openSubScreen(SubScreen.ICC) },
                        trailing = { Chevron() },
                    )
                    ThinDivider()
                    SettingRow(
                        icon = Icons.Rounded.TextFields,
                        tint = Palette.Violet,
                        iconBackground = Color(0xFFF0ECFF),
                        title = "文件名前缀",
                        subtitle = "当前前缀：${state.prefix}",
                        onClick = { showPrefixDialog = true },
                        trailing = { Chevron() },
                    )
                    ThinDivider()
                    SettingRow(
                        icon = Icons.Rounded.Description,
                        tint = Palette.Cyan,
                        iconBackground = Palette.CyanSoft,
                        title = "保留图片元信息",
                        subtitle = "保留源 EXIF / XMP：$optionsSummary",
                        onClick = { vm.updateMetadataOptions(options.copy(preserveMetadata = !options.preserveMetadata)) },
                        trailing = {
                            HdrSwitch(
                                checked = options.preserveMetadata,
                                onCheckedChange = { vm.updateMetadataOptions(options.copy(preserveMetadata = it)) },
                            )
                        },
                    )
                    SubToggleRow(
                        title = "地址信息",
                        subtitle = "GPS 经纬度、海拔与拍摄地点",
                        checked = options.preserveLocation,
                        enabled = options.preserveMetadata,
                        onChange = { vm.updateMetadataOptions(options.copy(preserveLocation = it)) },
                    )
                    SubToggleRow(
                        title = "时间信息",
                        subtitle = "拍摄时间、时区偏移与亚秒",
                        checked = options.preserveTime,
                        enabled = options.preserveMetadata,
                        onChange = { vm.updateMetadataOptions(options.copy(preserveTime = it)) },
                    )
                    SubToggleRow(
                        title = "拍摄基本参数",
                        subtitle = "机型、镜头、光圈、快门与 ISO",
                        checked = options.preserveCamera,
                        enabled = options.preserveMetadata,
                        onChange = { vm.updateMetadataOptions(options.copy(preserveCamera = it)) },
                    )
                    if (options.preserveMetadata && !(options.preserveTime && options.preserveLocation && options.preserveCamera)) {
                        Text(
                            "关闭任一子项时，源 XMP 会整体跳过，避免其中隐藏的位置/时间字段随文件导出。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Faint,
                            modifier = Modifier.padding(start = 54.dp, end = 8.dp, bottom = 8.dp),
                        )
                    }
                    ThinDivider()
                    SettingRow(
                        icon = Icons.AutoMirrored.Rounded.Label,
                        tint = Palette.Mint,
                        iconBackground = Palette.GreenSoft,
                        title = "IPTC 标签",
                        subtitle = if (state.iptc.filledFieldCount() == 0) "标题、关键词、作者、版权与地点" else "已填写 ${state.iptc.filledFieldCount()} 组 IPTC 标签",
                        onClick = { vm.openSubScreen(SubScreen.IPTC) },
                        trailing = { Chevron() },
                    )
                    ThinDivider()
                    SettingRow(
                        icon = Icons.Rounded.Bookmark,
                        tint = Palette.Amber,
                        iconBackground = Palette.AmberSoft,
                        title = "导入 HDR 标签",
                        subtitle = when {
                            state.importedTags == null -> "从 .xmp 或图片导入 hdrgm 标签"
                            state.importedTagError != null -> "${state.importedTagsName ?: "已导入"} · 无法应用"
                            state.useImportedTags -> "${state.importedTagsName ?: "已导入"} · 已启用"
                            else -> "${state.importedTagsName ?: "已导入"} · 未启用"
                        },
                        onClick = { vm.openSubScreen(SubScreen.HDR_TAGS) },
                        trailing = { Chevron() },
                    )
                }
            }

            Spacer(Modifier.height(22.dp))
            SectionLabel("设备与 HDR")
            Spacer(Modifier.height(8.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)) {
                Column {
                    SettingRow(
                        icon = Icons.Rounded.Monitor,
                        tint = Palette.Blue,
                        iconBackground = Palette.BlueSoft,
                        title = "支持的 HDR 类型",
                        subtitle = if (labels.isEmpty()) "正在读取屏幕能力…" else labels.joinToString(" · "),
                        onClick = { vm.openSubScreen(SubScreen.HDR_TYPES) },
                        trailing = { Chevron() },
                    )
                    ThinDivider()
                    SettingRow(
                        icon = Icons.Rounded.PhoneAndroid,
                        tint = Palette.Violet,
                        iconBackground = Color(0xFFF0ECFF),
                        title = "系统版本与机型",
                        subtitle = profile?.let { "${it.summary.model} · Android ${it.summary.androidVersion}（API ${it.summary.sdk}）" }
                            ?: "正在读取设备信息…",
                        onClick = { vm.openSubScreen(SubScreen.DEVICE_INFO) },
                        trailing = { Chevron() },
                    )
                    ThinDivider()
                    SettingRow(
                        icon = Icons.Rounded.Speed,
                        tint = Palette.Amber,
                        iconBackground = Palette.AmberSoft,
                        title = "HDR 调度检测",
                        subtitle = "检测屏幕与系统是否真正给 HDR 分配了亮度余量" +
                            (state.hdrProbe?.result?.title?.let { " · $it" } ?: ""),
                        onClick = { vm.openSubScreen(SubScreen.HDR_CHECK) },
                        trailing = { Chevron() },
                    )
                    ThinDivider()
                    SettingRow(
                        icon = Icons.Rounded.Search,
                        tint = Palette.Cyan,
                        iconBackground = Palette.CyanSoft,
                        title = "Ultra HDR 检测",
                        subtitle = "本机解析 JPEG、hdrgm、ISO 21496-1 与增益图",
                        onClick = { vm.openSubScreen(SubScreen.ULTRA_HDR_DETECT) },
                        trailing = { Chevron() },
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
            FooterNote("全部算法与检测均在本机执行，不申请网络权限")
            Text(
                "HDR Studio $APP_VERSION",
                style = MaterialTheme.typography.labelSmall,
                color = Palette.Faint,
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
        }
    }

    if (showPrefixDialog) {
        PrefixDialog(
            currentPrefix = state.prefix,
            exampleSource = state.sourceSummary?.fileName ?: "IMG_0001.jpg",
            onDismiss = { showPrefixDialog = false },
            onConfirm = {
                vm.setPrefix(it)
                showPrefixDialog = false
            },
        )
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = Palette.Muted,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(start = 6.dp),
    )
}

@Composable
private fun Chevron() {
    Icon(Icons.Rounded.ChevronRight, null, tint = Palette.Faint, modifier = Modifier.size(20.dp))
}

@Composable
private fun SubToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 54.dp, top = 4.dp, bottom = 4.dp)
            .clickable(enabled = enabled, role = Role.Button) { onChange(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                color = if (enabled) Palette.Ink else Palette.Faint,
            )
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = if (enabled) Palette.Muted else Palette.Faint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        HdrSwitch(checked = checked, onCheckedChange = onChange, enabled = enabled)
    }
}

@Composable
private fun ComparePromo(state: HdrUiState, onClick: () -> Unit) {
    val ratio = state.activeTags?.maxDisplayRatio ?: state.params.sdrHdrRatio
    val has = state.sourceSummary != null
    val shape = RoundedCornerShape(28.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .shadow(22.dp, shape, clip = false, ambientColor = Palette.Blue.copy(alpha = 0.3f), spotColor = Palette.Blue.copy(alpha = 0.36f))
            .clip(shape)
            .background(Palette.HeroGradient)
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        Box(
            Modifier
                .size(190.dp)
                .align(Alignment.TopEnd)
                .padding(top = 0.dp, end = 0.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.08f)),
        )
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("SDR / HDR 对比", color = Color.White, style = MaterialTheme.typography.titleLarge)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "左 SDR · 右 HDR · 查看最高亮度比",
                        color = Color.White.copy(alpha = 0.78f),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, tint = Color.White, modifier = Modifier.size(19.dp))
                }
            }
            Spacer(Modifier.height(18.dp))
            if (has) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        "${(ratio * 100f).roundToInt()}%",
                        color = Color.White,
                        style = MaterialTheme.typography.displayMedium,
                        fontWeight = FontWeight.Black,
                    )
                    Spacer(Modifier.size(10.dp))
                    Column(Modifier.padding(bottom = 6.dp)) {
                        Text("最高亮度比", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall)
                        Text(
                            "HDR / SDR = ${String.format(java.util.Locale.US, "%.2f", ratio)}×",
                            color = Color.White.copy(alpha = 0.9f),
                            style = MaterialTheme.typography.labelLarge,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PromoBars(label = "SDR", active = false, color = Color.White.copy(alpha = 0.35f))
                    PromoBars(label = "HDR", active = true, color = Color.White)
                }
            } else {
                Text("导入图片后查看", color = Color.White, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "这里会并排显示同一张图的 SDR 基础图和 HDR 增益图。",
                    color = Color.White.copy(alpha = 0.78f),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun PromoBars(label: String, active: Boolean, color: Color) {
    Row(
        Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = if (active) 0.22f else 0.10f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(if (active) 8.dp else 6.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.size(5.dp))
        Text(label, color = color.copy(alpha = if (active) 1f else 0.8f), style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun PrefixDialog(
    currentPrefix: String,
    exampleSource: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var value by rememberSaveable(currentPrefix) { mutableStateOf(currentPrefix) }
    val clean = FileNames.cleanPrefix(value)
    var error by remember { mutableStateOf<String?>(null) }
    val example = remember(clean, exampleSource) { FileNames.exportName(clean.ifBlank { "HDR" }, exampleSource) }
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        containerColor = Color.White,
        title = { Text("修改文件名前缀", style = MaterialTheme.typography.titleLarge, color = Palette.Ink) },
        text = {
            Column {
                Text(
                    "导出的文件会以这个前缀命名，后接原图名与时间戳。",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = value,
                    onValueChange = {
                        value = it.take(40)
                        error = null
                    },
                    singleLine = true,
                    label = { Text("前缀") },
                    isError = error != null,
                    supportingText = {
                        Text(error ?: "例：$example", maxLines = 2, overflow = TextOverflow.Ellipsis)
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                if (clean.isBlank()) {
                    error = "前缀不能为空。"
                } else {
                    onConfirm(clean)
                }
            }) { Text("保存", color = Palette.Blue, fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = Palette.Muted) }
        },
    )
}
