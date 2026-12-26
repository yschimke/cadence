package ee.schimke.cadence.widgets

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import ee.schimke.composeai.rcplayer.protocol.RcAccessibilitySemantics
import ee.schimke.composeai.rcplayer.protocol.RcClickModifier
import ee.schimke.composeai.rcplayer.protocol.RcDocumentCodec
import ee.schimke.composeai.rcplayer.protocol.RcWireLimits
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every tap in a bundled template reads as a button to accessibility services. rc-players'
 * `clickable` writes no accessibility semantics of its own (AndroidX's alpha23 wrote a button role
 * for every click), so Cadence's one `cadenceClickable` modifier writes them: an
 * [RcAccessibilitySemantics] with a role, right before each [RcClickModifier].
 *
 * That the templates hold only operations their launcher profile reads needs no test of its own:
 * [HeadphoneTemplatesTest] and [NotificationTemplatesTest] capture them under that profile, and the
 * writer refuses anything outside it.
 */
// Robolectric only for the codec's tracing, which reads Android's Trace.
val ClickableRoleTest by testSuite {
  robolectricTestSuite<ClickableRoleTestContent>(
    "API 35",
    testConfig = TestConfig.robolectric { sdk = 35 },
  )
}

internal class ClickableRoleTestContent :
  RobolectricTestSuiteContent({
    test("every click is a button") {
      val templates = File(catalog, "designs").walk().filter { it.extension == "rc" }.toList()
      assertTrue(templates.isNotEmpty(), "no templates under $catalog")
      var clicks = 0
      val unlabelled = mutableListOf<String>()
      for (file in templates) {
        val operations = RcDocumentCodec.decode(file.readBytes(), RcWireLimits()).operations
        operations.forEachIndexed { index, operation ->
          if (operation !is RcClickModifier) return@forEachIndexed
          clicks++
          val semantics = operations.getOrNull(index - 1) as? RcAccessibilitySemantics
          if (semantics == null || semantics.role < 0) {
            unlabelled += "${file.relativeTo(catalog)}: click at operation $index"
          }
        }
      }
      assertTrue(clicks > 0, "no template has a tap")
      assertEquals(emptyList(), unlabelled, "taps with no button role")
    }
  })

private val catalog = File(requireNotNull(System.getProperty("cadence.livery.dir")))
