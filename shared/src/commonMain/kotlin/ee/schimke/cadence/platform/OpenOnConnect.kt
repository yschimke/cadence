package ee.schimke.cadence.platform

import androidx.compose.runtime.staticCompositionLocalOf

/** Has the operating system open Cadence when the headphones' drive is connected. */
interface OpenOnConnect {
  suspend fun isOn(): Boolean

  /**
   * Turns it on for the drive [target] is on, or off. Returns what stopped it, in words, or null
   * once done.
   */
  suspend fun set(on: Boolean, target: String): String?

  /** While it is on, follows [target] to another drive, or Cadence to where it is now installed. */
  suspend fun refresh(target: String)
}

/** Null where the platform can't do it, which hides the setting. */
val LocalOpenOnConnect = staticCompositionLocalOf<OpenOnConnect?> { null }
