package ee.schimke.cadence.widgets

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import ee.schimke.cadence.notifications.NotificationTemplate
import ee.schimke.livery.client.Clock
import ee.schimke.livery.client.PlanResult
import ee.schimke.livery.client.TemplateQuery
import ee.schimke.livery.notifications.LiveryNotifications
import ee.schimke.livery.protocol.Contract
import ee.schimke.livery.protocol.PlayerCapabilities
import ee.schimke.livery.protocol.Surfaces
import ee.schimke.livery.widgets.launcher.LiveryLauncherWidgetProvider
import java.io.File
import java.time.Instant
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import org.robolectric.RuntimeEnvironment

/**
 * The widget's catalog wiring: with nothing downloaded (no network in a test, and no catalog has
 * been fetched), the planner draws the catalog the APK ships, through the same [WidgetLivery] the
 * widget uses, experiments and on-disk stores included.
 */
val WidgetLiveryTest by testSuite {
  robolectricTestSuite<WidgetLiveryTestContent>(
    "API 35",
    testConfig = TestConfig.robolectric { sdk = 35 },
  )
}

internal class WidgetLiveryTestContent :
  RobolectricTestSuiteContent({
    testFixture {
      object {
        val contract =
          json.decodeFromString(
            Contract.serializer(),
            File(catalogDir, "contracts/headphone-controls.json").readText(),
          )

        val caps =
          PlayerCapabilities(
            Surfaces.LAUNCHER_WIDGET,
            maxRcApiLevel = 7,
            profiles = setOf("widgets"),
            livePush = false,
            maxBytes = LiveryLauncherWidgetProvider.DEFAULT_TEMPLATE_MAX_BYTES,
          )

        suspend fun plans(livery: WidgetLivery) =
          contract.examples.map { (name, example) ->
            val result =
              livery.planner.forAppData(
                TemplateQuery(
                  HeadphoneControlsTemplate.CONTRACT,
                  caps,
                  widthDp = 240,
                  heightDp = 160,
                  minor = HeadphoneControlsTemplate.CONTRACT_MINOR,
                ),
                example,
              )
            name to assertIs<PlanResult.Ready>(result, "example '$name'").plan
          }
      }
    } asContextForEach
      {
        test("draws the bundled catalog before any download") {
          runBlocking {
            val livery =
              WidgetLivery(
                RuntimeEnvironment.getApplication(),
                Clock { Instant.parse("2026-11-20T00:00:00Z").toEpochMilli() },
              )
            assertTrue(livery.repository.current() != null, "the APK's catalog is in the assets")
            for ((name, plan) in plans(livery)) {
              assertEquals("headphone-default", plan.template.design?.id, "example '$name'")
              assertEquals(emptyMap(), plan.experiments, "example '$name': no season runs yet")
            }
          }
        }

        test("draws each seasons design only in its season") {
          runBlocking {
            val app = RuntimeEnvironment.getApplication()
            // At -> (design, the season on the plan, or null for none).
            val calendar =
              listOf(
                "2026-11-20T00:00:00Z" to ("headphone-default" to null),
                "2026-12-01T00:00:00Z" to ("headphone-winter" to "winter_2026"),
                "2026-12-19T12:00:00Z" to ("headphone-winter" to "winter_2026"),
                "2026-12-20T00:00:00Z" to ("headphone-christmas" to "christmas_2026"),
                "2026-12-25T00:00:00Z" to ("headphone-christmas" to "christmas_2026"),
                "2026-12-28T00:00:00Z" to ("headphone-new-year" to "new_year_2027"),
                "2026-12-31T23:00:00Z" to ("headphone-new-year" to "new_year_2027"),
                "2027-01-04T00:00:00Z" to ("headphone-winter" to "winter_2027"),
                "2027-01-20T00:00:00Z" to ("headphone-winter" to "winter_2027"),
                "2027-02-01T00:00:00Z" to ("headphone-default" to null),
                "2027-10-31T00:00:00Z" to ("headphone-halloween" to "halloween_2027"),
                "2027-11-02T00:00:00Z" to ("headphone-default" to null),
              )
            for ((at, expected) in calendar) {
              val (design, season) = expected
              val now = Instant.parse(at).toEpochMilli()
              for ((name, plan) in plans(WidgetLivery(app, Clock { now }))) {
                assertEquals(design, plan.template.design?.id, "example '$name' at $at")
                assertEquals(
                  setOfNotNull(season),
                  plan.experiments.keys,
                  "the season on the plan at $at",
                )
              }
            }
          }
        }

        test("the sync card follows the same season") {
          runBlocking {
            val app = RuntimeEnvironment.getApplication()
            for ((at, look) in
              listOf(
                "2026-11-20T00:00:00Z" to HeadphoneLook.Default,
                "2026-12-10T00:00:00Z" to HeadphoneLook.Winter,
                "2026-12-24T00:00:00Z" to HeadphoneLook.Christmas,
                "2027-01-01T00:00:00Z" to HeadphoneLook.NewYear,
                "2027-10-31T00:00:00Z" to HeadphoneLook.Halloween,
              )) {
              val now = Instant.parse(at).toEpochMilli()
              assertEquals(look, WidgetLivery(app, Clock { now }).seasonLook(), at)
            }
          }
        }

        test("redraws at each season boundary") {
          runBlocking {
            val manifest = WidgetLivery(RuntimeEnvironment.getApplication()).repository.current()
            fun next(at: String) =
              SeasonRedrawWorker.nextBoundary(manifest, Instant.parse(at).toEpochMilli())?.let {
                Instant.ofEpochMilli(it).toString()
              }
            assertEquals("2026-12-01T00:00:00Z", next("2026-11-20T00:00:00Z"))
            assertEquals("2026-12-20T00:00:00Z", next("2026-12-01T00:00:00Z"))
            assertEquals("2027-01-04T00:00:00Z", next("2026-12-31T23:00:00Z"))
            assertEquals("2027-10-24T00:00:00Z", next("2027-02-01T00:00:00Z"))
            assertEquals(null, next("2027-11-02T00:00:00Z"))
          }
        }

        /**
         * The widget's plan for every contract example, as the launcher widget provider asks for
         * it.
         */
        /** Notification bodies plan from the same bundled catalog, at SystemUI's capabilities. */
        test("plans the bundled notification template") {
          runBlocking {
            val livery = WidgetLivery(RuntimeEnvironment.getApplication())
            val notifications =
              json.decodeFromString(
                Contract.serializer(),
                File(catalogDir, "contracts/notification.json").readText(),
              )
            for ((name, example) in notifications.examples) for (heightDp in
              listOf(48, 80, 150, 256)) {
              val result =
                livery.planner.forAppData(
                  TemplateQuery(
                    NotificationTemplate.CONTRACT,
                    LiveryNotifications.DEFAULT_CAPABILITIES,
                    widthDp = 348,
                    heightDp = heightDp,
                    minor = NotificationTemplate.CONTRACT_MINOR,
                  ),
                  example,
                )
              val plan = assertIs<PlanResult.Ready>(result, "example '$name' at ${heightDp}dp").plan
              assertEquals("notification-default", plan.template.design?.id)
            }
          }
        }

        test("trusts only the catalog key") {
          val key = WidgetLivery.trustedKeys.single()
          assertEquals(WidgetLivery.CATALOG_KEY_ID, key.keyId)
          assertEquals(32, key.publicKey.size, "a raw Ed25519 public key")
          assertTrue(key.contractPrefixes.isEmpty(), "Cadence's own key signs every contract")
        }
      }
  })

private val catalogDir =
  File(requireNotNull(System.getProperty("cadence.livery.dir")) { "no cadence.livery.dir" })

private val json = Json { ignoreUnknownKeys = true }
