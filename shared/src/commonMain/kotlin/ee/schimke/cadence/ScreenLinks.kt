package ee.schimke.cadence

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * `cadence://screen/<name>` links that open a top-level screen. Debug builds only: they let a PR's
 * simulator build open at the screen it changed (a `Simulator: cadence://screen/settings` line in
 * the PR description).
 */
class ScreenLinks {
  /** The screen asked for and not yet opened. */
  var pending: Any? by mutableStateOf(null)
    internal set

  /** Opens the screen [link] names; false, and nothing happens, if it names none. */
  fun open(link: String): Boolean {
    val screen = screenForLink(link) ?: return false
    pending = screen
    return true
  }

  internal fun consume() {
    pending = null
  }

  companion object {
    const val PREFIX = "cadence://screen/"

    /** The link for each screen, by name: `settings`, `bluetooth-controls`, … */
    val screens: Map<String, Any> =
      listOf(
          Home,
          Devices,
          BluetoothControls,
          FileSync,
          ManageSync,
          Settings,
          Podcasts,
          CloudSync,
          AddPodcasts,
        )
        .associateBy { linkName(it::class.simpleName!!) }

    fun screenForLink(link: String): Any? =
      link
        .takeIf { it.startsWith(PREFIX, ignoreCase = true) }
        ?.substring(PREFIX.length)
        ?.substringBefore('?')
        ?.substringBefore('#')
        ?.trimEnd('/')
        ?.lowercase()
        ?.let(screens::get)

    /** `BluetoothControls` → `bluetooth-controls`. */
    internal fun linkName(typeName: String): String =
      typeName.replace(Regex("(?<=[a-z0-9])(?=[A-Z])"), "-").lowercase()
  }
}

/** Set only in debug builds; null turns screen links off. */
val LocalScreenLinks = staticCompositionLocalOf<ScreenLinks?> { null }
