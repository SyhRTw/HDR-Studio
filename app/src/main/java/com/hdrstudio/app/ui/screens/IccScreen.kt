package com.hdrstudio.app.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hdrstudio.app.HdrStudioViewModel
import com.hdrstudio.app.HdrUiState
import com.hdrstudio.app.image.IccProfiles
import com.hdrstudio.app.model.IccMode
import com.hdrstudio.app.ui.components.GlassCard
import com.hdrstudio.app.ui.components.HdrTopBar
import com.hdrstudio.app.ui.components.OutlineButton
import com.hdrstudio.app.ui.components.Pill
import com.hdrstudio.app.ui.components.ScrollPageContent
import com.hdrstudio.app.ui.components.StatLine
import com.hdrstudio.app.ui.components.ThinDivider
import com.hdrstudio.app.ui.theme.Palette

@Composable
fun IccScreen(state: HdrUiState, vm: HdrStudioViewModel) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.importCustomIcc(uri)
    }
    val config = state.iccConfig
    val sourceIcc = state.sourceInspection?.iccInfo
    val resolved = IccProfiles.resolve(androidx.compose.ui.platform.LocalContext.current, config)

    Column(Modifier.fillMaxSize()) {
        HdrTopBar(
            title = "ICC 配置",
            subtitle = "选择输出色彩空间与嵌入的色彩配置文件",
            onBack = { vm.goBack() },
        )
        ScrollPageContent {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("源图 ICC", style = MaterialTheme.typography.titleMedium, color = Palette.Ink, modifier = Modifier.weight(1f))
                        Pill(
                            text = if (sourceIcc != null) "已检测到" else "未内嵌",
                            background = if (sourceIcc != null) Palette.GreenSoft else Palette.Track,
                            foreground = if (sourceIcc != null) Palette.Mint else Palette.Muted,
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    if (sourceIcc != null) {
                        StatLine("描述", sourceIcc.description)
                        StatLine("色彩空间", sourceIcc.colorSpace)
                        StatLine("配置文件大小", "${sourceIcc.sizeBytes} 字节")
                    } else {
                        Text(
                            "源文件没有 ICC 配置文件，或它不是 JPEG / Exif 可识别的容器。处理管线会按 sRGB 读取没有配置文件的图片。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "输入图片会先统一转换到 sRGB 线性空间进行 HDR 算法处理；下面的输出 ICC 决定导出时的色彩转换与写入标记。",
                        style = MaterialTheme.typography.bodySmall,
                        color = Palette.Faint,
                    )
                }
            }

            Spacer(Modifier.height(16.dp))
            Text("输出 ICC", style = MaterialTheme.typography.labelMedium, color = Palette.Muted, modifier = Modifier.padding(start = 6.dp))
            Spacer(Modifier.height(8.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)) {
                Column {
                    IccOption(
                        title = "sRGB",
                        description = "标准色彩空间，兼容性最好；写入内置 sRGB ICC 配置。",
                        selected = config.mode == IccMode.SRGB,
                        onClick = { vm.setIccMode(IccMode.SRGB) },
                    )
                    ThinDivider()
                    IccOption(
                        title = "Display P3",
                        description = "广色域输出；像素从 sRGB 线性矩阵转换到 P3，并嵌入 Display P3 ICC。",
                        selected = config.mode == IccMode.DISPLAY_P3,
                        onClick = { vm.setIccMode(IccMode.DISPLAY_P3) },
                    )
                    ThinDivider()
                    IccOption(
                        title = "Rec.2020",
                        description = "BT.2020 色域与传输曲线；写入配套的 Rec.2020 ICC。",
                        selected = config.mode == IccMode.REC2020,
                        onClick = { vm.setIccMode(IccMode.REC2020) },
                    )
                    ThinDivider()
                    IccOption(
                        title = "自定义 ICC",
                        description = if (config.customName != null) {
                            "${config.customName} · ${config.customDescription ?: "RGB 配置"}"
                        } else {
                            "导入 .icc / .icm（要求 RGB 配置文件），作为色彩标记写入。"
                        },
                        selected = config.mode == IccMode.CUSTOM,
                        onClick = {
                            if (config.customPath != null) vm.setIccMode(IccMode.CUSTOM) else picker.launch(arrayOf("*/*"))
                        },
                    )
                    Spacer(Modifier.height(4.dp))
                    OutlineButton(
                        text = if (config.customName == null) "选择 ICC 文件" else "重新选择 ICC 文件",
                        onClick = { picker.launch(arrayOf("*/*")) },
                        icon = Icons.Rounded.UploadFile,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                }
            }

            Spacer(Modifier.height(16.dp))
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                corner = 22.dp,
                elevation = 8.dp,
            ) {
                Column {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            if (resolved.warning == null) Icons.Rounded.CheckCircle else Icons.Rounded.Info,
                            null,
                            tint = if (resolved.warning == null) Palette.Mint else Palette.Amber,
                            modifier = Modifier.size(18.dp).padding(top = 1.dp),
                        )
                        Spacer(Modifier.size(8.dp))
                        Column {
                            Text(
                                "当前输出：${config.summary()}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Palette.Ink,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                if (resolved.warning != null) {
                                    resolved.warning
                                } else if (config.mode == IccMode.SRGB) {
                                    "导出时把像素按 sRGB 曲线编码并嵌入 ICC 标记；普通 SDR 与 Ultra HDR 基础图共用同一配置文件。"
                                } else {
                                    "导出时进行 ${config.summary()} 色域矩阵转换，再按该配置的传递函数编码；增益图以转换后的基础图为基准。"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Palette.Muted,
                            )
                        }
                    }
                    if (resolved.info != null) {
                        Spacer(Modifier.height(10.dp))
                        ThinDivider()
                        StatLine("将嵌入的描述", resolved.info.description)
                        StatLine("色彩空间", resolved.info.colorSpace)
                        StatLine("大小", "${resolved.info.sizeBytes} 字节")
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "提示：图片预览始终按 sRGB 显示以便比较 HDR 效果，色彩配置差异在导出文件中生效。HDR 标签与增益图始终保留，不受 ICC 选择影响。",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Faint,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun IccOption(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .background(if (selected) Palette.BlueSoft.copy(alpha = 0.55f) else Color.Transparent)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(
            selected = selected,
            onClick = onClick,
            colors = RadioButtonDefaults.colors(
                selectedColor = Palette.Blue,
                unselectedColor = Palette.Faint,
            ),
        )
        Column(Modifier.weight(1f).padding(start = 2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
            Text(description, style = MaterialTheme.typography.bodySmall, color = Palette.Muted)
        }
    }
}
