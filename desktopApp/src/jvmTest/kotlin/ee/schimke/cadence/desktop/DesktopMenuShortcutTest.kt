package ee.schimke.cadence.desktop

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyShortcut
import ee.schimke.cadence.DesktopSection
import kotlin.test.Test
import kotlin.test.assertEquals

class DesktopMenuShortcutTest {
  @Test
  fun everyDesktopSectionHasAUniqueShortcut() {
    for (isMac in listOf(false, true)) {
      val shortcuts = DesktopSection.entries.map { it.menuShortcut(isMac = isMac) }
      assertEquals(
        DesktopSection.entries.size,
        shortcuts.toSet().size,
        "Each DesktopSection must map to a distinct shortcut (isMac=$isMac)",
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
