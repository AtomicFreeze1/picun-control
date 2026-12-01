package io.github.picuncontrol.update

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * F-Droid build: no self-updater and no network access. F-Droid delivers updates itself.
 * Same API as the GitHub build so shared UI compiles unchanged.
 */
object Updater {
  const val supported = false
  private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
  val state: StateFlow<UpdateState> = _state.asStateFlow()

  fun autoEnabled(context: Context): Boolean = false
  fun setAuto(context: Context, on: Boolean) = Unit
  fun onAppStart(context: Context) = Unit
  fun check(context: Context, manual: Boolean) = Unit
  fun install(context: Context) = Unit
  fun dismissPrompt() = Unit
}
