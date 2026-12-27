package com.hdrstudio.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hdrstudio.app.ui.components.HdrLogo
import com.hdrstudio.app.ui.components.OutlineButton
import com.hdrstudio.app.ui.theme.Palette

/**
 * The main About tab stays intentionally quiet: logo, name and one entry to the
 * About secondary page.
 */
@Composable
fun AboutScreen(onOpenAbout: () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(bottom = 150.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            HdrLogo(size = 126.dp)
            Spacer(Modifier.height(24.dp))
            Text(
                "HDR Studio",
                style = MaterialTheme.typography.headlineLarge,
                color = Palette.Ink,
                fontWeight = FontWeight.Black,
                letterSpacing = (-0.5).sp,
            )
            Spacer(Modifier.height(22.dp))
            OutlineButton(
                text = "关于与致谢",
                onClick = onOpenAbout,
                icon = Icons.Rounded.Info,
            )
        }
    }
}
