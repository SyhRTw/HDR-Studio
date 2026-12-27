package com.hdrstudio.app.ui.screens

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
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hdrstudio.app.HdrStudioViewModel
import com.hdrstudio.app.HdrUiState
import com.hdrstudio.app.model.AboutLinks
import com.hdrstudio.app.model.APP_VERSION
import com.hdrstudio.app.ui.components.GlassCard
import com.hdrstudio.app.ui.components.HdrTopBar
import com.hdrstudio.app.ui.components.IconBubble
import com.hdrstudio.app.ui.components.Pill
import com.hdrstudio.app.ui.components.ScrollPageContent
import com.hdrstudio.app.ui.theme.Palette

@Composable
fun AboutDetailScreen(state: HdrUiState, vm: HdrStudioViewModel) {
    val uriHandler = LocalUriHandler.current
    Column(Modifier.fillMaxSize()) {
        HdrTopBar(
            title = "关于",
            subtitle = "原仓库与开源项目致谢",
            onBack = { vm.goBack() },
        )
        ScrollPageContent {
            Text(
                "仓库",
                style = MaterialTheme.typography.labelMedium,
                color = Palette.Muted,
                letterSpacing = 0.6.sp,
                modifier = Modifier.padding(start = 6.dp),
            )
            Spacer(Modifier.height(8.dp))

            RepositorySlot(
                index = "01",
                eyebrow = "我的原仓库",
                title = AboutLinks.OWN_REPOSITORY_URL
                    .removePrefix("https://github.com/")
                    .removePrefix("http://github.com/")
                    .trimEnd('/')
                    .ifBlank { "待填写" },
                subtitle = if (AboutLinks.OWN_REPOSITORY_URL.isBlank()) {
                    "位置已预留，填入原仓库地址后会在这里显示并可点击跳转。"
                } else {
                    "点击打开 HDR Studio 的原仓库。"
                },
                url = AboutLinks.OWN_REPOSITORY_URL,
                icon = Icons.Rounded.Bookmark,
                iconTint = Palette.Muted,
                iconBackground = Palette.Track,
                placeholder = AboutLinks.OWN_REPOSITORY_URL.isBlank(),
                onOpen = { url ->
                    runCatching { uriHandler.openUri(url) }
                },
            )

            Spacer(Modifier.height(14.dp))

            RepositorySlot(
                index = "02",
                eyebrow = "使用的开源项目",
                title = "${AboutLinks.LIQUID_GLASS_AUTHOR} / ${AboutLinks.LIQUID_GLASS_REPOSITORY}",
                subtitle = "液态玻璃底栏 · 作者 ${AboutLinks.LIQUID_GLASS_AUTHOR} · Apache-2.0",
                url = AboutLinks.LIQUID_GLASS_URL,
                icon = Icons.Rounded.Info,
                iconTint = Palette.Blue,
                iconBackground = Palette.BlueSoft,
                placeholder = false,
                onOpen = { url ->
                    runCatching { uriHandler.openUri(url) }
                },
            )

            Spacer(Modifier.height(18.dp))
            GlassCard(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(16.dp),
                corner = 22.dp,
                elevation = 8.dp,
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Rounded.Info, null, tint = Palette.Cyan, modifier = Modifier.size(18.dp).padding(top = 1.dp))
                    Spacer(Modifier.size(8.dp))
                    Column {
                        Text(
                            "HDR Studio $APP_VERSION",
                            style = MaterialTheme.typography.titleSmall,
                            color = Palette.Ink,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            "应用自身以 MIT 协议开源；完整第三方组件与许可证见仓库中的 THIRD_PARTY_NOTICES.md 与 licenses/。",
                            style = MaterialTheme.typography.bodySmall,
                            color = Palette.Muted,
                        )
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun RepositorySlot(
    index: String,
    eyebrow: String,
    title: String,
    subtitle: String,
    url: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconTint: Color,
    iconBackground: Color,
    placeholder: Boolean,
    onOpen: (String) -> Unit,
) {
    val clickable = url.isNotBlank()
    GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(0.dp),
        corner = 24.dp,
        elevation = 10.dp,
    ) {
        val rowModifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .then(
                if (clickable) {
                    Modifier.clickable(role = Role.Button) { onOpen(url) }
                } else Modifier
            )
            .padding(18.dp)
        Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    index,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (placeholder) Palette.Faint else Palette.Blue,
                    fontWeight = FontWeight.Black,
                )
                Spacer(Modifier.height(8.dp))
                IconBubble(icon = icon, tint = iconTint, background = iconBackground, size = 42.dp)
            }
            Spacer(Modifier.size(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    eyebrow,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (placeholder) Palette.Muted else Palette.Blue,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (placeholder) Palette.Faint else Palette.Ink,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Palette.Muted,
                )
            }
            Spacer(Modifier.size(10.dp))
            if (clickable) {
                Pill(
                    text = "GitHub",
                    background = Palette.BlueSoft,
                    foreground = Palette.Blue,
                )
                Spacer(Modifier.size(4.dp))
                Icon(
                    Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = "打开 GitHub 仓库",
                    tint = Palette.Blue,
                    modifier = Modifier.size(18.dp),
                )
            } else {
                Pill(
                    text = "预留",
                    background = Palette.Track,
                    foreground = Palette.Muted,
                )
            }
        }
    }
}
