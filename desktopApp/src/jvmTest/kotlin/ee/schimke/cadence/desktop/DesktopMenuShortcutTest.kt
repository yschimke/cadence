package ee.schimke.cadence.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.DesktopSection
import kotlin.test.assertEquals

val DesktopMenuShortcutTest by testSuite {
  for (isMac in listOf(false, true)) {
    test(
      "every desktop section has a unique shortcut on ${if (isMac) "a Mac" else "Windows and Linux"}",
    ) {
      val shortcuts = DesktopSection.entries.map { it.menuShortcut(isMac = isMac) }
      assertEquals(
        DesktopSection.entries.size,
        shortcuts.toSet().size,
        "Each DesktopSection must map to a distinct shortcut",
      )
      assertEquals(
        KeyShortcut(Key.One, ctrl = !isMac, meta = isMac),
        DesktopSection.Library.menuShortcut(isMac = isMac),
      )
      assertEquals(
        KeyShortcut(Key.Seven, ctrl = !isMac, meta = isMac),
        DesktopSection.Settings.menuShortcut(isMac = isMac),
      )
    }
  }
}
