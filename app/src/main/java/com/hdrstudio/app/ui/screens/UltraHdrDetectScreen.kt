package com.hdrstudio.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hdrstudio.app.HdrStudioViewModel
import com.hdrstudio.app.HdrUiState
import com.hdrstudio.app.model.HdrTags
import com.hdrstudio.app.model.UltraHdrInspection
import com.hdrstudio.app.ui.components.GlassCard
import com.hdrstudio.app.ui.components.HdrTopBar
import com.hdrstudio.app.ui.components.IconBubble
import com.hdrstudio.app.ui.components.OutlineButton
import com.hdrstudio.app.ui.components.Pill
import com.hdrstudio.app.ui.components.ScrollPageContent
import com.hdrstudio.app.ui.components.StatLine
import com.hdrstudio.app.ui.components.ThinDivider
import com.hdrstudio.app.ui.theme.Palette
import java.util.Locale
import kotlin.math.pow

@Composable
fun UltraHdrDetectScreen(state: HdrUiState, vm: HdrStudioViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.detectUltraHdr(uri)
    }
    fun pick() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    Column(Modifier.fillMaxSize()) {
        HdrTopBar(
            title = "Ultra HDR 检测",
            subtitle = "在本地判定图片是否带有 Ultra HDR 增益图",
            onBack = { vm.goBack() },
        )
        ScrollPageContent {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp), corner = 24.dp, elevation = 8.dp) {
                Column {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(Icons.Rounded.Search, null, tint = Palette.Blue, modifier = Modifier.size(20.dp).padding(top = 1.dp))
                        Spacer(Modifier.size(9.dp))
                        Column {
                            Text("检测原理", style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "源码在本机读取文件字节：扫描 JPEG 标记，检查 MPF、GContainer XMP、hdrgm 合并/增益图元数据以及 ISO 21496-1 APP2。Android 14+ 还会调用系统 Gainmap 解码做交叉验证。",
                                style = MaterialTheme.typography.bodySmall,
                                color = Palette.Muted,
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlineButton(
                            text = "选择图片",
                            onClick = { pick() },
                            icon = Icons.Rounded.PhotoLibrary,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.sourceSummary != null) {
                            OutlineButton(
                                text = "检测当前图片",
                                onClick = { vm.detectCurrentImage() },
                                icon = Icons.Rounded.Search,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            when {
                state.detecting -> {
                    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(28.dp)) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = Palette.Blue, strokeWidth = 2.5.dp, modifier = Modifier.size(30.dp))
                            Spacer(Modifier.height(12.dp))
                            Text("正在本地解析图片结构…", style = MaterialTheme.typography.bodyMedium, color = Palette.Muted)
                        }
                    }
                }
                state.ultraDetect == null -> {
                    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(24.dp)) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(Palette.BlueSoft),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(Icons.Rounded.Search, null, tint = Palette.Blue, modifier = Modifier.size(28.dp))
                            }
                            Spacer(Modifier.height(14.dp))
                            Text("上传一张图片开始检测", style = MaterialTheme.typography.titleLarge, color = Palette.Ink)
                            Spacer(Modifier.height(5.dp))
                            Text(
                                "如果是带增益图的 HDR 图片，会显示 Ultra HDR；否则显示普通 SDR。",
                                style = MaterialTheme.typography.bodySmall,
                                color = Palette.Muted,
                            )
                            Spacer(Modifier.height(16.dp))
                            OutlineButton(
                                text = "选择图片",
                                onClick = { pick() },
                                icon = Icons.Rounded.PhotoLibrary,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
                else -> {
                    DetectionResult(state.ultraDetect, state.ultraDetectName ?: "图片")
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlineButton(
                            text = "选择其他图片",
                            onClick = { pick() },
                            icon = Icons.Rounded.PhotoLibrary,
                            modifier = Modifier.weight(1f),
                        )
                        if (state.sourceSummary != null) {
                            OutlineButton(
                                text = "检测当前图片",
                                onClick = { vm.detectCurrentImage() },
                                icon = Icons.Rounded.Search,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Text(
                "检测完全在本机完成，不上传图片、不调用网络。Ultra HDR 是 Google / Android 的图片格式规范；本工具与 Google 无关联。",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Faint,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun DetectionResult(result: UltraHdrInspection, name: String) {
    val parserUltra = result.isUltraHdr
    val systemUltra = result.systemGainMapDetected == true
    val verdictUltra = parserUltra || systemUltra
    val title = if (verdictUltra) "Ultra HDR 图片" else "普通 SDR 图片"
    val subtitle = when {
        parserUltra && result.tagsSource != null -> "检测到增益图与 ${result.tagsSource} 元数据，这是一张 Ultra HDR 图片。"
        parserUltra -> "检测到增益图及 Ultra HDR 元数据，这是一张 Ultra HDR 图片。"
        systemUltra -> "系统 Gainmap API 检测到增益图；文件级解析未找到完整 hdrgm 元数据，可能来自其他 HDR 封装或厂商格式。"
        !result.isJpeg -> "这不是 JPEG 图片，无法包含 Ultra HDR / JPEG_R 结构；按普通 SDR 处理。"
        else -> "没有找到可用的增益图 + hdrgm / ISO 21496-1 组合，这是一张普通 SDR 图片。"
    }
    val accent = if (verdictUltra) Palette.Blue else Palette.Muted
    val accentSoft = if (verdictUltra) Palette.BlueSoft else Palette.Track

    Column {
        val shape = RoundedCornerShape(28.dp)
        Box(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(
                    if (verdictUltra) Palette.CoolGradient
                    else Brush.linearGradient(listOf(Color(0xFF253247), Color(0xFF47566C)))
                )
                .padding(20.dp),
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBubble(
                        icon = if (verdictUltra) Icons.Rounded.CheckCircle else Icons.Rounded.Close,
                        tint = if (verdictUltra) Palette.Blue else Palette.Muted,
                        background = Color.White.copy(alpha = 0.9f),
                        size = 50.dp,
                    )
                    Spacer(Modifier.size(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("判定结果", color = Color.White.copy(alpha = 0.78f), style = MaterialTheme.typography.labelMedium)
                        Text(title, color = Color.White, style = MaterialTheme.typography.headlineMedium)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(subtitle, color = Color.White.copy(alpha = 0.92f), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    name,
                    color = Color.White.copy(alpha = 0.7f),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("文件与结构", style = MaterialTheme.typography.titleMedium, color = Palette.Ink, modifier = Modifier.weight(1f))
                    Pill(
                        text = result.format,
                        background = accentSoft,
                        foreground = accent,
                    )
                }
                Spacer(Modifier.height(6.dp))
                StatLine("文件大小", "${String.format(Locale.US, "%.2f", result.fileSize / 1_000_000f)} MB")
                StatLine("图片尺寸", if (result.width != null && result.height != null) "${result.width} × ${result.height}" else "未知")
                StatLine("JPEG 图像数", if (result.isJpeg) result.imageCount.toString() else "非 JPEG")
                StatLine("含增益图", yesNo(result.hasGainMapImage))
                StatLine("MPF 多图索引", if (result.hasMpf) "存在" + (result.mpfImageCount?.let { " · $it 张" } ?: "") else "未检测到")
                StatLine("GContainer 增益图长度", result.gainMapLength?.let { "$it 字节" } ?: "未声明")
                StatLine("hdrgm:Version", listOfNotNull(result.primaryHdrVersion, result.secondaryHdrVersion).distinct().joinToString(" / ").ifBlank { "未检测到" })
                StatLine("primary XMP", yesNo(result.hasPrimaryXmp))
                StatLine("次级图 XMP", yesNo(result.hasSecondaryXmp))
                StatLine("ISO 21496-1 APP2", if (result.hasSecondaryIsoMetadata) "次级图存在" + if (result.hasPrimaryIsoMetadata) " · 主图版本段" else "" else "未检测到")
                ThinDivider()
                StatLine("系统 Gainmap API", when (result.systemGainMapDetected) {
                    true -> "检测到增益图"
                    false -> "未检测到增益图"
                    null -> "Android 14 以下不做此项"
                })
                StatLine("EXIF / ICC / IPTC", listOf(
                    "EXIF" to result.exifPresent,
                    "ICC" to result.iccPresent,
                    "IPTC" to result.iptcPresent,
                ).joinToString(" · ") { (k, v) -> "$k ${if (v) "有" else "无"}" })
                if (result.notes.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    result.notes.forEach { note ->
                        Row(Modifier.padding(vertical = 2.dp), verticalAlignment = Alignment.Top) {
                            Icon(Icons.Rounded.Info, null, tint = Palette.Amber, modifier = Modifier.size(14.dp).padding(top = 1.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(note, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                        }
                    }
                }
            }
        }

        result.tags?.let { tags ->
            Spacer(Modifier.height(14.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("检测到的 HDR 标签", style = MaterialTheme.typography.titleMedium, color = Palette.Ink, modifier = Modifier.weight(1f))
                        result.tagsSource?.let { Pill(text = it, background = Palette.BlueSoft, foreground = Palette.Blue) }
                    }
                    Spacer(Modifier.height(6.dp))
                    TagRow("GainMapMin", tags.gainMapMin)
                    TagRow("GainMapMax", tags.gainMapMax)
                    TagRow("Gamma", tags.gamma)
                    TagRow("OffsetSDR", tags.offsetSdr)
                    TagRow("OffsetHDR", tags.offsetHdr)
                    TagRow("HDRCapacityMin", tags.hdrCapacityMin)
                    TagRow("HDRCapacityMax", tags.hdrCapacityMax)
                    TagRow("BaseRenditionIsHDR", tags.baseRenditionIsHdr?.let { it.toString() })
                    tags.toEffective()?.let { effective ->
                        ThinDivider()
                        StatLine("可达到的最高亮度比", "${fmt(2f.pow(effective.hdrCapacityMax))}×  (${(2f.pow(effective.hdrCapacityMax) * 100f).toInt()}%)", valueColor = Palette.Blue)
                        StatLine("最大内容增益", "${fmt(2f.pow(effective.gainMapMax))}×")
                    }
                }
            }
        }
    }
}

@Composable
private fun TagRow(name: String, value: String?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("hdrgm:$name", style = MaterialTheme.typography.bodySmall, color = Palette.Muted, modifier = Modifier.weight(1f))
        Text(
            value ?: "未设置",
            style = MaterialTheme.typography.bodySmall,
            color = if (value != null) Palette.Ink else Palette.Faint,
            fontWeight = if (value != null) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

@Composable
private fun TagRow(name: String, value: Float?) = TagRow(name, value?.let(::fmt))

private fun yesNo(v: Boolean): String = if (v) "是" else "否"

private fun fmt(v: Float): String {
    val rounded = kotlin.math.round(v * 1_000_000f) / 1_000_000f
    return if (rounded == kotlin.math.round(rounded)) rounded.toInt().toString() else String.format(Locale.US, "%.6f", rounded).trimEnd('0').trimEnd('.')
}
