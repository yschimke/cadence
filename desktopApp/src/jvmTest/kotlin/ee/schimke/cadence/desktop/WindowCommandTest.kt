package ee.schimke.cadence.desktop

import androidx.compose.ui.input.key.Key
import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.DesktopSection
import kotlin.test.assertEquals
import kotlin.test.assertNull

val WindowCommandTest by testSuite {
  test("control and a number opens a section") {
    assertEquals(
      WindowCommand.Open(DesktopSection.Devices),
      windowCommand(Key.Three, ctrl = true, otherModifier = false),
    )
  }

  test("full screen and quit have their usual keys") {
    assertEquals(WindowCommand.FullScreen, windowCommand(Key.F11, false, false))
    assertEquals(WindowCommand.Quit, windowCommand(Key.Q, true, false))
  }

  test("typing is left alone") {
    assertNull(windowCommand(Key.Three, ctrl = false, otherModifier = false))
    assertNull(windowCommand(Key.Q, ctrl = false, otherModifier = false))
    assertNull(windowCommand(Key.Q, ctrl = true, otherModifier = true))
  }

  test("the portal's colour scheme reply is understood") {
    assertEquals(true, prefersDark("(<<uint32 1>>,)"))
    assertEquals(false, prefersDark("(<<uint32 2>>,)"))
    assertEquals(false, prefersDark("(<<uint32 0>>,)"))
    assertNull(prefersDark(""))
  }
}
