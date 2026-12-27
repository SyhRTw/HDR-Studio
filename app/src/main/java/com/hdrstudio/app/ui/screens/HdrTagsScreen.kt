package com.hdrstudio.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hdrstudio.app.HdrStudioViewModel
import com.hdrstudio.app.HdrUiState
import com.hdrstudio.app.model.HdrTags
import com.hdrstudio.app.ui.components.GlassCard
import com.hdrstudio.app.ui.components.HdrSwitch
import com.hdrstudio.app.ui.components.HdrTopBar
import com.hdrstudio.app.ui.components.OutlineButton
import com.hdrstudio.app.ui.components.Pill
import com.hdrstudio.app.ui.components.ScrollPageContent
import com.hdrstudio.app.ui.components.StatLine
import com.hdrstudio.app.ui.components.ThinDivider
import com.hdrstudio.app.ui.theme.Palette
import java.util.Locale
import kotlin.math.pow

@Composable
fun HdrTagsScreen(state: HdrUiState, vm: HdrStudioViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importHdrTags(uri)
    }
    val sourceTags = state.sourceInspection?.ultraHdr?.tags
    val imported = state.importedTags
    val valid = imported != null && state.importedTagError == null

    Column(Modifier.fillMaxSize()) {
        HdrTopBar(
            title = "导入 HDR 标签",
            subtitle = "读取 hdrgm 增益图参数，并可接管导出的 HDR 标签",
            onBack = { vm.goBack() },
        )
        ScrollPageContent {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp), corner = 22.dp, elevation = 8.dp) {
                Column {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.Info, null, tint = Palette.Blue, modifier = Modifier.size(18.dp).padding(top = 1.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "支持导入 .xmp 文件，或任何内嵌了 Ultra HDR / hdrgm 标签的图片。导入后可选择是否用它接管导出时的增益范围、Gamma、偏移与峰值容量。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle("当前图片的 HDR 标签")
            Spacer(Modifier.height(8.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column {
                    when {
                        state.sourceSummary == null -> Text(
                            "请先在「修改」页选择图片。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                        sourceTags == null || !sourceTags.hasGainMetadata() && sourceTags.version == null -> Text(
                            "当前图片未检测到 hdrgm 标签。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                        else -> {
                            TagsTable(sourceTags)
                            Spacer(Modifier.height(8.dp))
                            OutlineButton(
                                text = "使用当前图片的标签",
                                onClick = { vm.importHdrTagsFromCurrentImage() },
                                icon = Icons.Rounded.CheckCircle,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(18.dp))
            SectionTitle("导入的 HDR 标签")
            Spacer(Modifier.height(8.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column {
                    if (imported == null) {
                        Text(
                            "尚未导入。可从 XMP 侧车文件或另一张 Ultra HDR 图片读取 hdrgm 标签。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    state.importedTagsName ?: "已导入标签",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Palette.Ink,
                                    maxLines = 1,
                                )
                                Text(
                                    "hdrgm:Version=${imported.version ?: "1.0"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Palette.Muted,
                                )
                            }
                            Pill(
                                text = when {
                                    state.importedTagError != null -> "无法应用"
                                    state.useImportedTags -> "已启用"
                                    else -> "未启用"
                                },
                                background = when {
                                    state.importedTagError != null -> Palette.RedSoft
                                    state.useImportedTags -> Palette.GreenSoft
                                    else -> Palette.Track
                                },
                                foreground = when {
                                    state.importedTagError != null -> Palette.Red
                                    state.useImportedTags -> Palette.Mint
                                    else -> Palette.Muted
                                },
                            )
                        }
                        if (state.importedTagError != null) {
                            Spacer(Modifier.height(8.dp))
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Palette.RedSoft)
                                    .padding(10.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Icon(Icons.Rounded.Warning, null, tint = Palette.Red, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.size(7.dp))
                                Text(state.importedTagError, style = MaterialTheme.typography.bodySmall, color = Palette.Red)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        TagsTable(imported)
                        Spacer(Modifier.height(10.dp))
                        ThinDivider()
                        Row(
                            Modifier.fillMaxWidth().padding(top = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("导出时应用导入的标签", style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
                                Text(
                                    if (valid) "接管增益范围、Gamma、偏移与峰值容量；亮度比与 Gamma 滑块会锁定。" else "标签不可应用，请查看上方错误。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Palette.Muted,
                                )
                            }
                            HdrSwitch(
                                checked = state.useImportedTags,
                                onCheckedChange = { vm.setUseImportedTags(it) },
                                enabled = valid,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlineButton(
                            text = "选择 .xmp / 图片",
                            onClick = { picker.launch(arrayOf("*/*")) },
                            icon = Icons.Rounded.FileOpen,
                            modifier = Modifier.weight(1f),
                        )
                        if (imported != null) {
                            OutlineButton(
                                text = "清除",
                                onClick = { vm.clearImportedTags() },
                                icon = Icons.Rounded.DeleteOutline,
                                tint = Palette.Red,
                                modifier = Modifier.weight(0.55f),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "提示：导入的标签必须描述 SDR 基底图（BaseRenditionIsHDR=False）。标签中的 GainMapMax、HDRCapacityMax 等值会原样写入新生成的 Ultra HDR 主/次图元数据，因此请确认其范围适合你的画面。",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Faint,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = Palette.Muted,
        letterSpacing = 0.6.sp,
        modifier = Modifier.padding(start = 6.dp),
    )
}

@Composable
private fun TagsTable(tags: HdrTags) {
    Column {
        TagLine("Version", tags.version)
        TagLine("GainMapMin", tags.gainMapMin?.let { fmt(it) })
        TagLine("GainMapMax", tags.gainMapMax?.let { fmt(it) })
        TagLine("Gamma", tags.gamma?.let { fmt(it) })
        TagLine("OffsetSDR", tags.offsetSdr?.let { fmt(it) })
        TagLine("OffsetHDR", tags.offsetHdr?.let { fmt(it) })
        TagLine("HDRCapacityMin", tags.hdrCapacityMin?.let { fmt(it) })
        TagLine("HDRCapacityMax", tags.hdrCapacityMax?.let { fmt(it) })
        TagLine("BaseRenditionIsHDR", tags.baseRenditionIsHdr?.toString())
        val effective = tags.toEffective()
        if (effective != null) {
            ThinDivider()
            StatLine("最高显示亮度比", "${fmt(2f.pow(effective.hdrCapacityMax))}×  (${(2f.pow(effective.hdrCapacityMax) * 100f).toInt()}%)", valueColor = Palette.Blue)
            StatLine("增益图内容峰值", "${fmt(2f.pow(effective.gainMapMax))}×")
        }
    }
}

@Composable
private fun TagLine(name: String, value: String?) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("hdrgm:$name", style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.weight(1f))
        Text(
            value ?: "未设置",
            style = MaterialTheme.typography.bodySmall,
            color = if (value != null) Palette.Ink else Palette.Faint,
            fontWeight = if (value != null) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

private fun fmt(v: Float): String {
    val rounded = kotlin.math.round(v * 1_000_000f) / 1_000_000f
    return if (rounded == kotlin.math.round(rounded)) rounded.toInt().toString() else String.format(Locale.US, "%.6f", rounded).trimEnd('0').trimEnd('.')
}
