package ee.schimke.cadence

import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals

val ScreenNameTest by testSuite {
  test("screen name is the route type without arguments") {
    assertEquals("Home", screenName("ee.schimke.cadence.Home"))
    assertEquals("DeviceFiles", screenName("ee.schimke.cadence.DeviceFiles/{address}"))
    assertEquals("Browser", screenName("ee.schimke.cadence.Browser?url={url}"))
  }
}
