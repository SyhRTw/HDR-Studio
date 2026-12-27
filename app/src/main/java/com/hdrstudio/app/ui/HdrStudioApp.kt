package com.hdrstudio.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hdrstudio.app.HdrStudioViewModel
import com.hdrstudio.app.HdrUiState
import com.hdrstudio.app.model.MainTab
import com.hdrstudio.app.model.SubScreen
import com.hdrstudio.app.ui.components.AppBackground
import com.hdrstudio.app.ui.components.GlassBottomBar
import com.hdrstudio.app.ui.screens.AboutDetailScreen
import com.hdrstudio.app.ui.screens.AboutScreen
import com.hdrstudio.app.ui.screens.CompareScreen
import com.hdrstudio.app.ui.screens.DeviceInfoScreen
import com.hdrstudio.app.ui.screens.EditScreen
import com.hdrstudio.app.ui.screens.HdrCheckScreen
import com.hdrstudio.app.ui.screens.HdrTagsScreen
import com.hdrstudio.app.ui.screens.HdrTypesScreen
import com.hdrstudio.app.ui.screens.IccScreen
import com.hdrstudio.app.ui.screens.IptcScreen
import com.hdrstudio.app.ui.screens.SettingsScreen
import com.hdrstudio.app.ui.screens.UltraHdrDetectScreen
import com.hdrstudio.app.ui.theme.HdrStudioTheme
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.flow.collectLatest

private data class RouteKey(val tab: MainTab, val sub: SubScreen)

@Composable
fun HdrStudioApp(vm: HdrStudioViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val snackbarHostState = remember { SnackbarHostState() }

    // Window chrome is set by MainActivity; keep the probe in sync with the actual
    // window after configuration changes and when this screen first composes.
    LaunchedEffect(activity) {
        activity?.let { vm.refreshWindowState(it.window.colorMode) }
    }
    LaunchedEffect(vm) {
        vm.messages.collectLatest { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message, duration = SnackbarDuration.Short)
        }
    }
    BackHandler(enabled = state.subScreen != SubScreen.NONE || state.tab != MainTab.EDIT) {
        vm.goBack()
    }

    HdrStudioTheme {
        Box(Modifier.fillMaxSize()) {
            val backdrop = rememberLayerBackdrop {
                drawRect(Color(0xFFF4F7FC))
                drawContent()
            }
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                AppBackground()
                val route = RouteKey(state.tab, state.subScreen)
                Crossfade(targetState = route, animationSpec = tween(220), label = "hdr-route") { key ->
                    if (key.sub != SubScreen.NONE) {
                        SecondaryRoute(key.sub, state, vm)
                    } else {
                        when (key.tab) {
                            MainTab.EDIT -> EditScreen(state, vm)
                            MainTab.SETTINGS -> SettingsScreen(state, vm)
                            MainTab.ABOUT -> AboutScreen(onOpenAbout = { vm.openSubScreen(SubScreen.ABOUT_PAGE) })
                        }
                    }
                }
            }
            if (state.subScreen == SubScreen.NONE) {
                GlassBottomBar(
                    backdrop = backdrop,
                    selectedTab = state.tab,
                    onSelect = vm::selectTab,
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = if (state.subScreen == SubScreen.NONE) 92.dp else 14.dp)
                    .padding(horizontal = 16.dp),
            ) {
                SnackbarHost(hostState = snackbarHostState)
            }
        }
    }
}

@Composable
private fun SecondaryRoute(screen: SubScreen, state: HdrUiState, vm: HdrStudioViewModel) {
    when (screen) {
        SubScreen.COMPARE -> CompareScreen(state, vm)
        SubScreen.ICC -> IccScreen(state, vm)
        SubScreen.HDR_TAGS -> HdrTagsScreen(state, vm)
        SubScreen.IPTC -> IptcScreen(state, vm)
        SubScreen.HDR_TYPES -> HdrTypesScreen(state, vm)
        SubScreen.DEVICE_INFO -> DeviceInfoScreen(state, vm)
        SubScreen.HDR_CHECK -> HdrCheckScreen(state, vm)
        SubScreen.ULTRA_HDR_DETECT -> UltraHdrDetectScreen(state, vm)
        SubScreen.ABOUT_PAGE -> AboutDetailScreen(state, vm)
        SubScreen.NONE -> Unit
    }
}
