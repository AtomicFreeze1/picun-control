package io.github.picuncontrol.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.launch

private enum class Screen { Scan, Device, Settings, Advanced }

@Composable
fun PicunRoot(vm: AppViewModel = viewModel()) {
  val state by vm.state.collectAsStateWithLifecycle()
  val snackbar = remember { SnackbarHostState() }
  val context = LocalContext.current

  LaunchedEffect(vm) {
    vm.messages.collect { message ->
      // Newest message wins; stale ones would otherwise queue up for many seconds.
      snackbar.currentSnackbarData?.dismiss()
      launch { snackbar.showSnackbar(message.resolve(context)) }
    }
  }

  BackHandler(enabled = state.activeAddress != null) {
    when {
      state.showAdvanced -> vm.setAdvanced(false)
      state.showSettings -> vm.setSettings(false)
      else -> vm.disconnect()
    }
  }

  val screen = when {
    state.activeAddress == null -> Screen.Scan
    state.showAdvanced -> Screen.Advanced
    state.showSettings -> Screen.Settings
    else -> Screen.Device
  }

  Box(Modifier.fillMaxSize()) {
    LiquidBackground()
    AnimatedContent(
      targetState = screen,
      transitionSpec = {
        val forward = targetState.ordinal > initialState.ordinal
        (fadeIn(tween(260)) + scaleIn(tween(320), initialScale = if (forward) 0.94f else 1.04f)) togetherWith
          (fadeOut(tween(180)) + scaleOut(tween(260), targetScale = if (forward) 1.04f else 0.94f))
      },
      label = "screen",
    ) { target ->
      when (target) {
        Screen.Scan -> ScanScreen(state, vm)
        Screen.Device -> DeviceScreen(state, vm)
        Screen.Settings -> SettingsScreen(state, vm)
        Screen.Advanced -> AdvancedScreen(state, vm)
      }
    }
    UpdateDialogHost()
    SnackbarHost(
      snackbar,
      modifier = Modifier
        .align(Alignment.BottomCenter)
        .windowInsetsPadding(WindowInsets.navigationBars),
    ) { data -> GlassToast(data.visuals.message) }
  }
}
