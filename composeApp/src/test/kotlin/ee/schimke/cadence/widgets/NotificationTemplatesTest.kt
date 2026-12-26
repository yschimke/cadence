@file:Suppress("RestrictedApi", "RestrictedApiAndroidX")

package ee.schimke.cadence.widgets

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import ee.schimke.cadence.notifications.NotificationTemplate
import ee.schimke.cadence.notifications.NotificationTemplateContent
import ee.schimke.composeai.rcwidget.creation.rcWidgetHostAction
import ee.schimke.livery.capture.DesignFolder
import ee.schimke.livery.capture.cmp.LiveryCapture
import ee.schimke.livery.client.BindResult
import ee.schimke.livery.client.ContractBinder
import ee.schimke.livery.instantiate.InstantiateResult
import ee.schimke.livery.instantiate.TemplateInstantiator
import ee.schimke.livery.notifications.LiveryNotifications
import ee.schimke.livery.protocol.Contract
import ee.schimke.livery.protocol.SizeRange
import ee.schimke.livery.protocol.Surfaces
import ee.schimke.livery.protocol.Target
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.toByteString

/**
 * Captures the notification body's Livery template ([NotificationTemplateContent]) and checks it is
 * the one committed in `composeApp/livery/designs/notification-default/`. Run with
 * `-Pcadence.livery.regenerate=true` to write it instead, after changing the drawing.
 */
// Captured with `livery-capture-cmp`, which needs no Android. Robolectric is here for the icons,
// drawn as paths read from an android.graphics.Path (Compose's Path on Android): native graphics,
// as the legacy mode stubs it out and every icon was captured empty.
val NotificationTemplatesTest by testSuite {
  robolectricTestSuite<NotificationTemplatesTestContent>(
    "API 35",
    testConfig =
      TestConfig.robolectric {
        sdk = 35
        qualifiers = "mdpi"
      },
  )
}

internal class NotificationTemplatesTestContent :
  RobolectricTestSuiteContent({
    test("template is current") {
      runBlocking {
        val t = NotificationTemplate
        val name = "notification-w${t.MIN_WIDTH_DP}-h${t.MIN_HEIGHT_DP}"
        val captured =
          LiveryCapture.capture(
            Target(
              Surfaces.NOTIFICATION,
              rcApiLevel = 7,
              profiles = listOf("widgets"),
              size = SizeRange(t.MIN_WIDTH_DP, null, t.MIN_HEIGHT_DP, t.MAX_HEIGHT_DP),
            ),
            t.CAPTURE_WIDTH_DP,
            t.CAPTURE_HEIGHT_DP,
            source = mapOf("composable" to "NotificationTemplateContent"),
          ) {
            NotificationTemplateContent(
              onOpen = rcWidgetHostAction(name = t.OPEN, payload = t.OPEN),
              onCancel = rcWidgetHostAction(name = t.CANCEL, payload = t.CANCEL),
            )
          }
        val folder = DesignFolder(design)
        if (regenerate) {
          folder.write(mapOf(name to captured))
          println("Livery: wrote the notification template to $design")
        } else {
          assertEquals(emptyList(), folder.check(mapOf(name to captured)), STALE)
        }
      }
    }

    /** Each of the contract's examples, bound and instantiated as SystemUI is handed it. */
    test("there are templates and examples") {
      assertTrue(Notifications.templates.isNotEmpty(), "no captured templates")
      assertTrue(Notifications.contract.examples.isNotEmpty(), "no examples")
    }

    for (rc in Notifications.templates) for ((name, example) in Notifications.contract.examples) {
      test("${rc.name} with '$name' fits the notification budget") {
        runBlocking {
          val bindings =
            (ContractBinder.bind(Notifications.contract, example) as BindResult.Ok).bindings
          val out = TemplateInstantiator { _, _, _ ->
            null
          }
            .instantiate(
              rc.readBytes().toByteString(),
              bindings,
              600,
              400,
              maxBytes = LiveryNotifications.DEFAULT_MAX_BYTES,
              numericActions = true,
            )
          assertTrue(out is InstantiateResult.Ok, "$out")
        }
      }
    }
  })

private const val STALE =
  "the committed notification template is stale: run ./gradlew :composeApp:testDebugUnitTest " +
    "--tests '*NotificationTemplatesTest*' -Pcadence.livery.regenerate=true"

/** What is committed. In an object, as the suite reads it while its tests are registered. */
private object Notifications {
  val catalog =
    File(requireNotNull(System.getProperty("cadence.livery.dir")) { "no cadence.livery.dir" })

  val design = File(catalog, "designs/notification-default")

  val contract = Json {
    ignoreUnknownKeys = true
  }
    .decodeFromString(
      Contract.serializer(),
      File(catalog, "contracts/notification.json").readText(),
    )

  val templates = design.listFiles().orEmpty().filter { it.extension == "rc" }.sorted()
}

private val regenerate = System.getProperty("cadence.livery.regenerate") == "true"

private val design
  get() = Notifications.design
