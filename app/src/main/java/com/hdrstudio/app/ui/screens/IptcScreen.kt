package com.hdrstudio.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.hdrstudio.app.HdrStudioViewModel
import com.hdrstudio.app.HdrUiState
import com.hdrstudio.app.model.IptcFields
import com.hdrstudio.app.ui.components.GlassCard
import com.hdrstudio.app.ui.components.HdrTopBar
import com.hdrstudio.app.ui.components.Pill
import com.hdrstudio.app.ui.components.ScrollPageContent
import com.hdrstudio.app.ui.theme.Palette

@Composable
fun IptcScreen(state: HdrUiState, vm: HdrStudioViewModel) {
    val f = state.iptc
    var keywordsText by rememberSaveable(state.sourceSummary?.fileName, f.keywords.size == 0, state.sourceInspection?.iptc != null) {
        mutableStateOf(f.keywords.joinToString(", "))
    }
    fun update(block: (IptcFields) -> IptcFields) = vm.updateIptc(block(f))

    Column(Modifier.fillMaxSize().imePadding()) {
        HdrTopBar(
            title = "IPTC 标签",
            subtitle = "写入 JPEG 的 IPTC IIM（APP13）字段",
            onBack = { vm.goBack() },
        )
        ScrollPageContent(bottomPadding = 40.dp) {
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp), corner = 22.dp, elevation = 8.dp) {
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("IPTC 元信息", style = MaterialTheme.typography.titleMedium, color = Palette.Ink)
                            Text(
                                "这些字段会以 UTF-8 编码写入导出 JPEG；空字段不写入。",
                                style = MaterialTheme.typography.bodySmall,
                                color = Palette.Muted,
                            )
                        }
                        Pill(text = "已填 ${f.filledFieldCount()} 项", background = Palette.GreenSoft, foreground = Palette.Mint)
                    }
                    Spacer(Modifier.height(6.dp))
                    TextButton(
                        onClick = {
                            keywordsText = ""
                            vm.updateIptc(IptcFields())
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) { Text("清空全部", color = Palette.Muted) }
                }
            }
            Spacer(Modifier.height(12.dp))
            GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(16.dp)) {
                Column {
                    IptcField("标题（Object Name / 2:05）", f.title, singleLine = true) { v -> update { it.copy(title = v) } }
                    IptcField(
                        "关键词（2:25，逗号分隔）",
                        keywordsText,
                        singleLine = true,
                    ) { v ->
                        keywordsText = v
                        val list = v.split(',', '，', ';', '；').map { it.trim() }.filter { it.isNotEmpty() }
                        update { it.copy(keywords = list) }
                    }
                    IptcField("作者（By-line / 2:80）", f.author, singleLine = true) { v -> update { it.copy(author = v) } }
                    IptcField("版权声明（Copyright / 2:116）", f.copyright, singleLine = true) { v -> update { it.copy(copyright = v) } }
                    IptcField("城市（City / 2:90）", f.city, singleLine = true) { v -> update { it.copy(city = v) } }
                    IptcField("省份 / 州（2:95）", f.state, singleLine = true) { v -> update { it.copy(state = v) } }
                    IptcField("国家（2:101）", f.country, singleLine = true) { v -> update { it.copy(country = v) } }
                    IptcField("供稿方（Credit / 2:110）", f.credit, singleLine = true) { v -> update { it.copy(credit = v) } }
                    IptcField("创建日期（2:55，YYYYMMDD）", f.dateCreated, singleLine = true) { v ->
                        update { it.copy(dateCreated = v.filter { ch -> ch.isDigit() }.take(8)) }
                    }
                    IptcField("标题补充（Headline / 2:105）", f.headline, singleLine = true) { v -> update { it.copy(headline = v) } }
                    IptcField("描述（Caption / 2:120）", f.description, singleLine = false) { v -> update { it.copy(description = v) } }
                }
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "IPTC 标签独立于「保留图片元信息」开关：这里填写或从源图读取的内容都会随 HDR 图片导出，方便在图片库、媒体资产系统中识别。",
                style = MaterialTheme.typography.bodySmall,
                color = Palette.Faint,
                modifier = Modifier.padding(horizontal = 6.dp),
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun IptcField(
    label: String,
    value: String,
    singleLine: Boolean,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= if (singleLine) 1000 else 2000) onChange(it) },
        label = { Text(label, style = MaterialTheme.typography.bodySmall) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp),
        shape = RoundedCornerShape(14.dp),
        textStyle = MaterialTheme.typography.bodyMedium,
    )
}
