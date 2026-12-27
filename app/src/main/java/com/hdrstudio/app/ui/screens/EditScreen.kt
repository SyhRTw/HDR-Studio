package com.hdrstudio.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hdrstudio.app.FileNames
import com.hdrstudio.app.HdrStudioViewModel
import com.hdrstudio.app.HdrUiState
import com.hdrstudio.app.model.HdrParams
import com.hdrstudio.app.model.HdrTagSource
import com.hdrstudio.app.model.MainTab
import com.hdrstudio.app.model.SubScreen
import com.hdrstudio.app.ui.components.GlassCard
import com.hdrstudio.app.ui.components.GradientButton
import com.hdrstudio.app.ui.components.HdrLogo
import com.hdrstudio.app.ui.components.HdrSlider
import com.hdrstudio.app.ui.components.HistogramCard
import com.hdrstudio.app.ui.components.HdrTopBar
import com.hdrstudio.app.ui.components.OutlineButton
import com.hdrstudio.app.ui.components.Pill
import com.hdrstudio.app.ui.components.RoundIconButton
import com.hdrstudio.app.ui.components.TwoWayToggle
import com.hdrstudio.app.ui.theme.Palette
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun EditScreen(state: HdrUiState, vm: HdrStudioViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) vm.loadImage(uri)
    }
    fun pick() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))

    Column(Modifier.fillMaxSize()) {
        HdrTopBar(
            eyebrow = "HDR STUDIO",
            title = "修改",
            subtitle = "把一张 SDR 图片转换为真正的 Ultra HDR",
            actions = {
                RoundIconButton(
                    icon = Icons.Rounded.PhotoLibrary,
                    contentDescription = "选择图片",
                    onClick = { pick() },
                )
            },
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(start = 18.dp, end = 18.dp, bottom = 128.dp),
        ) {
            PreviewCard(state = state, onPick = { pick() }, onToggleHdr = vm::setPreviewShowHdr)
            val summary = state.sourceSummary
            if (summary != null) {
                Spacer(Modifier.height(12.dp))
                SourceMetaRow(state)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlineButton(
                        text = "SDR / HDR 对比",
                        onClick = { vm.openSubScreen(SubScreen.COMPARE) },
                        icon = Icons.Rounded.Compare,
                        modifier = Modifier.weight(1f),
                    )
                    OutlineButton(
                        text = "更换图片",
                        onClick = { pick() },
                        icon = Icons.Rounded.PhotoLibrary,
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(14.dp))
                GradientButton(
                    text = if (state.exportInProgress) "正在生成 HDR 图片…" else "导出 Ultra HDR 图片",
                    onClick = { vm.exportImage() },
                    enabled = !state.loadingSource,
                    loading = state.exportInProgress,
                    icon = Icons.Rounded.Download,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(7.dp))
                Text(
                    "保存到相册 · Pictures/HDR Studio · ${FileNames.exportName(state.prefix, summary.fileName)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
                state.exportResult?.let { result ->
                    Spacer(Modifier.height(14.dp))
                    ExportResultCard(result)
                }
                Spacer(Modifier.height(14.dp))
                HistogramCard(
                    isHdrMode = state.previewShowHdr,
                    sdr = state.histogramSdr,
                    hdr = state.histogramHdr,
                    updating = state.rendering,
                    onModeChange = vm::setPreviewShowHdr,
                )
            }
            Spacer(Modifier.height(18.dp))
            ParamsCard(state, vm)
            Spacer(Modifier.height(14.dp))
            Text(
                "Ultra HDR 需要 HDR 屏幕与支持它的系统相册才能展示真实高光；普通设备会自动显示 SDR 基础图。所有处理均在本机完成。",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Faint,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
        }
    }
}

@Composable
private fun PreviewCard(state: HdrUiState, onPick: () -> Unit, onToggleHdr: (Boolean) -> Unit) {
    val shape = RoundedCornerShape(30.dp)
    Box(
        Modifier
            .fillMaxWidth()
            .height(350.dp)
            .shadow(
                elevation = 22.dp,
                shape = shape,
                clip = false,
                ambientColor = Palette.Blue.copy(alpha = 0.14f),
                spotColor = Palette.Blue.copy(alpha = 0.20f),
            )
            .clip(shape)
            .background(Color(0xFF081628))
            .border(1.dp, Color.White.copy(alpha = 0.12f), shape),
    ) {
        val summary = state.sourceSummary
        when {
            state.loadingSource -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                        Spacer(Modifier.height(12.dp))
                        Text("正在载入图片…", color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            summary == null -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.linearGradient(
                                listOf(Color(0xFF07182D), Color(0xFF0A3158), Color(0xFF0C4B7A))
                            )
                        ),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 22.dp, end = 20.dp)
                            .size(150.dp)
                            .clip(CircleShape)
                            .background(Color(0x3325C8F4)),
                    )
                    Column(
                        Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        HdrLogo(size = 82.dp)
                        Spacer(Modifier.height(16.dp))
                        Text("还没有图片", color = Color.White, style = MaterialTheme.typography.titleLarge)
                        Spacer(Modifier.height(5.dp))
                        Text(
                            "选择一张 SDR 图片，开始生成 Ultra HDR",
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Spacer(Modifier.height(18.dp))
                        OutlineButton(
                            text = "选择图片",
                            onClick = onPick,
                            icon = Icons.Rounded.PhotoLibrary,
                            tint = Color.White,
                        )
                    }
                }
            }
            else -> {
                val bitmap = if (state.previewShowHdr) state.previewHdr ?: state.previewSdr else state.previewSdr
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = if (state.previewShowHdr) "HDR 预览" else "SDR 预览",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit,
                    )
                }
                // Scrims keep overlays legible regardless of the photo behind them.
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(94.dp)
                        .align(Alignment.TopCenter)
                        .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))),
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(122.dp)
                        .align(Alignment.BottomCenter)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.68f)))),
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Pill(
                        text = summary.fileName,
                        background = Color.Black.copy(alpha = 0.36f),
                        foreground = Color.White,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.size(8.dp))
                    if (summary.sourceIsUltraHdr) {
                        Pill(
                            text = "源图 Ultra HDR",
                            background = Palette.Blue.copy(alpha = 0.9f),
                            foreground = Color.White,
                        )
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(14.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    TwoWayToggle(
                        left = "SDR",
                        right = "HDR",
                        rightSelected = state.previewShowHdr,
                        onSelect = onToggleHdr,
                        modifier = Modifier,
                    )
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            "峰值亮度",
                            color = Color.White.copy(alpha = 0.72f),
                            style = MaterialTheme.typography.labelSmall,
                        )
                        Text(
                            "${((state.activeTags?.maxDisplayRatio ?: state.params.sdrHdrRatio) * 100f).roundToInt()}%",
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                        )
                    }
                }
                if (state.rendering) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 56.dp, end = 16.dp)
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.42f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(17.dp))
                    }
                }
                if (state.previewSdr == null && state.previewHdr == null) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.5.dp)
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceMetaRow(state: HdrUiState) {
    val s = state.sourceSummary ?: return
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Pill(text = "${s.width} × ${s.height}", background = Color.White.copy(alpha = 0.82f), foreground = Palette.InkSoft)
        Pill(text = s.format, background = Color.White.copy(alpha = 0.82f), foreground = Palette.InkSoft)
        if (s.wasDownscaled) {
            Pill(
                text = "导出 ${s.exportWidth} × ${s.exportHeight}",
                background = Palette.AmberSoft,
                foreground = Color(0xFF9A5B00),
            )
        }
        s.captureTime?.let { Pill(text = it.take(19), background = Palette.BlueSoft, foreground = Palette.Blue) }
        if (s.hasGps) Pill(text = "含位置", background = Palette.GreenSoft, foreground = Palette.Mint)
        s.camera?.let { Pill(text = it, background = Palette.BlueSoft, foreground = Palette.Blue) }
        if (s.hasXmp) Pill(text = "XMP", background = Color.White.copy(alpha = 0.82f), foreground = Palette.InkSoft)
        if (s.hasIcc) Pill(text = "ICC", background = Color.White.copy(alpha = 0.82f), foreground = Palette.InkSoft)
        if (s.hasIptc) Pill(text = "IPTC", background = Color.White.copy(alpha = 0.82f), foreground = Palette.InkSoft)
    }
}

@Composable
private fun ExportResultCard(result: com.hdrstudio.app.model.ExportResult) {
    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp), corner = 22.dp, elevation = 8.dp) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(11.dp)).background(Palette.GreenSoft),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Palette.Mint, modifier = Modifier.size(19.dp))
                }
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("已导出", style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
                    Text(
                        result.fileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Pill(
                    text = if (result.verifiedUltraHdr) "Ultra HDR 结构校验通过" else "结构校验未通过",
                    background = if (result.verifiedUltraHdr) Palette.GreenSoft else Palette.RedSoft,
                    foreground = if (result.verifiedUltraHdr) Palette.Mint else Palette.Red,
                    icon = if (result.verifiedUltraHdr) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
                )
                Pill(text = "${(result.maxRatio * 100f).roundToInt()}%", background = Palette.BlueSoft, foreground = Palette.Blue)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "${result.width} × ${result.height} · ${String.format(Locale.US, "%.1f", result.bytes / 1_000_000f)} MB · ${result.metadataSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Muted,
            )
            Text(result.displayPath, style = MaterialTheme.typography.bodySmall, color = Palette.Faint)
        }
    }
}

@Composable
private fun ParamsCard(state: HdrUiState, vm: HdrStudioViewModel) {
    val p = state.params
    val imported = state.useImportedTags && state.importedTags != null
    val tags = state.activeTags
    GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp)) {
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("HDR 效果", style = MaterialTheme.typography.titleLarge, color = Palette.Ink)
                    Text("拖动即实时预览", style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
                }
                TextButton(onClick = { vm.resetParams() }) {
                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.size(4.dp))
                    Text("重置", style = MaterialTheme.typography.labelMedium)
                }
            }
            if (imported && tags != null) {
                Spacer(Modifier.height(6.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Palette.BlueSoft)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Icon(Icons.Rounded.CheckCircle, null, tint = Palette.Blue, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.size(8.dp))
                    Column {
                        Text("已应用导入的 HDR 标签", style = MaterialTheme.typography.labelLarge, color = Palette.Blue)
                        Text(
                            "亮度比峰值 ${(tags.maxDisplayRatio * 100f).roundToInt()}%、Gamma ${String.format(Locale.US, "%.2f", tags.gamma)} 由标签接管；亮度、对比度与质量仍可调整。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            HdrSlider(
                label = "HDR 质量",
                valueText = "${p.quality}%",
                value = p.quality.toFloat(),
                valueRange = 50f..100f,
                steps = 49,
                onChange = { vm.updateQuality(it.roundToInt()) },
                supportText = "主图 JPEG 与增益图的压缩质量，越高细节越完整、文件越大。",
            )
            HdrSlider(
                label = "HDR Gamma",
                valueText = if (imported && tags != null) String.format(Locale.US, "%.2f", tags.gamma) else String.format(Locale.US, "%.2f", p.gamma),
                value = if (imported && tags != null) tags.gamma else p.gamma,
                valueRange = 0.5f..2.0f,
                steps = 29,
                enabled = !imported,
                lockedByImport = imported,
                onChange = { vm.updateParams(p.copy(gamma = it)) },
                supportText = "较低 Gamma 提亮更多中间调，较高 Gamma 更聚焦高光。",
            )
            HdrSlider(
                label = "HDR 亮度",
                valueText = String.format(Locale.US, "%+.2f EV", p.brightnessEv),
                value = p.brightnessEv,
                valueRange = -2f..2f,
                steps = 79,
                onChange = { vm.updateParams(p.copy(brightnessEv = it)) },
                supportText = "以曝光值调整整张图的明暗基线，SDR 基础图与 HDR 同步变化。",
            )
            HdrSlider(
                label = "SDR / HDR 亮度比",
                valueText = if (imported && tags != null) String.format(Locale.US, "%.2f×", tags.maxDisplayRatio) else String.format(Locale.US, "%.2f×", p.sdrHdrRatio),
                value = if (imported) p.sdrHdrRatio else p.sdrHdrRatio,
                valueRange = 1f..8f,
                steps = 27,
                enabled = !imported,
                lockedByImport = imported,
                onChange = { vm.updateParams(p.copy(sdrHdrRatio = it)) },
                supportText = if (imported) "该值来自导入的 HDR 标签。" else "HDR 高光相对 SDR 的最高亮度倍数（${(p.sdrHdrRatio * 100f).roundToInt()}%）。",
            )
            HdrSlider(
                label = "HDR 对比度",
                valueText = String.format(Locale.US, "%.2f×", p.contrast),
                value = p.contrast,
                valueRange = 0.5f..2.0f,
                steps = 29,
                onChange = { vm.updateParams(p.copy(contrast = it)) },
                supportText = "以中灰为轴调整反差，让 HDR 高光层次更鲜明。",
            )
        }
    }
}
