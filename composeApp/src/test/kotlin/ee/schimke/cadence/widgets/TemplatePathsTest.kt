package ee.schimke.cadence.widgets

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import ee.schimke.composeai.rcplayer.protocol.RcDocumentCodec
import ee.schimke.composeai.rcplayer.protocol.RcPathData
import ee.schimke.composeai.rcplayer.protocol.RcWireLimits
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Every bundled template's paths have something in them. Icons are captured as paths read from an
 * `android.graphics.Path`; a capture under Robolectric's legacy graphics, which stubs that class
 * out, writes each one empty and the widget draws its buttons without their icons.
 */
val TemplatePathsTest by testSuite {
  robolectricTestSuite<TemplatePathsTestContent>(
    "API 35",
    testConfig = TestConfig.robolectric { sdk = 35 },
  )
}

internal class TemplatePathsTestContent :
  RobolectricTestSuiteContent({
    test("no template has an empty path") {
      val templates = File(catalog, "designs").walk().filter { it.extension == "rc" }.toList()
      assertTrue(templates.isNotEmpty(), "no templates under $catalog")
      val empty = templates.flatMap { file ->
        RcDocumentCodec.decode(file.readBytes(), RcWireLimits())
          .operations
          .filterIsInstance<RcPathData>()
          .filter { it.words.isEmpty() }
          .map { "${file.relativeTo(catalog)}: path ${it.idAndWinding}" }
      }
      assertEquals(emptyList(), empty, "captured without native graphics?")
    }
  })

private val catalog = File(requireNotNull(System.getProperty("cadence.livery.dir")))
