package io.github.picuncontrol.text

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration

/**
 * Text that is resolved against the current locale only when it is shown.
 * Lets the ViewModel and the BLE layer produce user-visible messages without
 * holding a Context or freezing a language.
 */
sealed interface UiText {
  /** Format arguments may themselves be [UiText]; they are resolved first. */
  class Res(@StringRes val id: Int, vararg val args: Any) : UiText

  class Plural(@PluralsRes val id: Int, val count: Int, vararg val args: Any) : UiText

  /** Verbatim text (system error messages, device names). */
  class Raw(val text: String) : UiText

  fun resolve(context: Context): String = when (this) {
    is Raw -> text
    is Res -> context.getString(id, *resolveArgs(context, args))
    is Plural -> context.resources.getQuantityString(id, count, *resolveArgs(context, args))
  }

  private fun resolveArgs(context: Context, args: Array<out Any>): Array<Any> =
    Array(args.size) { i -> args[i].let { if (it is UiText) it.resolve(context) else it } }
}

@Composable
fun UiText.asString(): String {
  // Reading the configuration makes the text recompose when the locale/configuration changes.
  LocalConfiguration.current
  return resolve(LocalContext.current)
}
