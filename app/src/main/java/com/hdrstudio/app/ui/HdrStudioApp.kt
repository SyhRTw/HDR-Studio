package com.hdrstudio.app.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

private data class RouteKey(val tab: MainTab, val sub: SubScreen)

private fun backDestinationFor(tab: MainTab, sub: SubScreen): RouteKey? = when {
    sub != SubScreen.NONE -> RouteKey(tab, SubScreen.NONE)
    tab != MainTab.EDIT -> RouteKey(MainTab.EDIT, SubScreen.NONE)
    else -> null
}

@Composable
fun HdrStudioApp(vm: HdrStudioViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    // Predictive-back gesture state. The destination route is composed beneath
    // the current page while the system back gesture is in progress, so the
    // gesture reveals the real previous screen instead of a placeholder.
    var backProgress by remember { mutableFloatStateOf(0f) }
    var backSwipeSign by remember { mutableFloatStateOf(1f) }
    var backPreviewRoute by remember { mutableStateOf<RouteKey?>(null) }
    var gestureSerial by remember { mutableIntStateOf(0) }
    var cleanupJob by remember { mutableStateOf<Job?>(null) }
    var cancelJob by remember { mutableStateOf<Job?>(null) }
    val backDestination = backDestinationFor(state.tab, state.subScreen)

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

    PredictiveBackHandler(enabled = backDestination != null) { backEvents ->
        cleanupJob?.cancel()
        cancelJob?.cancel()
        val liveState = vm.state.value
        val destination = backDestinationFor(liveState.tab, liveState.subScreen)
            ?: return@PredictiveBackHandler

        gestureSerial += 1
        val serial = gestureSerial
        backPreviewRoute = destination
        backProgress = 0f
        backSwipeSign = 1f
        try {
            backEvents.collect { event ->
                backProgress = event.progress.coerceIn(0f, 1f)
                backSwipeSign = when (event.swipeEdge) {
                    BackEventCompat.EDGE_RIGHT -> -1f
                    BackEventCompat.EDGE_LEFT -> 1f
                    else -> 1f
                }
            }
            // The platform committed the gesture. Finish the remaining travel
            // quickly, then navigate; the preview overlay stays until the root
            // Crossfade has settled underneath it.
            if (backProgress < 0.999f) {
                animate(
                    initialValue = backProgress,
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 90),
                ) { value, _ -> backProgress = value }
            }
            vm.goBack()
            cleanupJob = scope.launch {
                delay(260)
                if (serial == gestureSerial) {
                    backPreviewRoute = null
                    backProgress = 0f
                }
            }
        } catch (e: CancellationException) {
            // The user reversed the gesture. Spring the page back and drop the
            // destination preview only after the motion has finished.
            cancelJob = scope.launch {
                animate(
                    initialValue = backProgress,
                    targetValue = 0f,
                    animationSpec = spring(dampingRatio = 0.88f, stiffness = 650f),
                ) { value, _ -> backProgress = value }
                if (serial == gestureSerial) {
                    backPreviewRoute = null
                    backProgress = 0f
                }
            }
            throw e
        }
    }

    HdrStudioTheme {
        Box(Modifier.fillMaxSize()) {
            val backdrop = rememberLayerBackdrop {
                drawRect(Color(0xFFF4F7FC))
                drawContent()
            }
            val route = RouteKey(state.tab, state.subScreen)
            val cardShape = remember { RoundedCornerShape(28.dp) }
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                AppBackground()
                Box(Modifier.fillMaxSize()) {
                    backPreviewRoute?.let { destination ->
                        Box(Modifier.fillMaxSize()) {
                            AppBackground()
                            RouteContent(destination, state, vm)
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val progress = backProgress
                                val previewing = backPreviewRoute != null
                                if (previewing && progress > 0f) {
                                    val following = 1f - 0.08f * progress
                                    scaleX = following
                                    scaleY = following
                                    translationX = backSwipeSign * size.width * 0.18f * progress
                                    alpha = 1f - progress * progress
                                    shadowElevation = 18.dp.toPx() * progress
                                    shape = cardShape
                                    clip = true
                                } else {
                                    scaleX = 1f
                                    scaleY = 1f
                                    translationX = 0f
                                    alpha = 1f
                                    shadowElevation = 0f
                                    clip = false
                                }
                            },
                    ) {
                        AppBackground()
                        Crossfade(targetState = route, animationSpec = tween(220), label = "hdr-route") { key ->
                            RouteContent(key, state, vm)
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
private fun RouteContent(key: RouteKey, state: HdrUiState, vm: HdrStudioViewModel) {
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
