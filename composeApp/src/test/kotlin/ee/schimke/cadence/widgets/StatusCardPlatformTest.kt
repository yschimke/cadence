@file:Suppress("RestrictedApi", "RestrictedApiAndroidX")

package ee.schimke.cadence.widgets

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.remote.core.CoreDocument
import androidx.compose.remote.core.RemoteComposeBuffer
import androidx.compose.remote.core.operations.Theme
import androidx.compose.remote.core.operations.layout.Component
import androidx.compose.remote.player.core.platform.AndroidRemoteContext
import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testSuite
import de.infix.testBalloon.integration.robolectric.RobolectricTestSuiteContent
import de.infix.testBalloon.integration.robolectric.robolectric
import de.infix.testBalloon.integration.robolectric.robolectricTestSuite
import ee.schimke.cadence.podcasts.StatusCardButton
import ee.schimke.cadence.podcasts.StatusCardExtras
import ee.schimke.cadence.podcasts.StatusCardPool
import ee.schimke.cadence.podcasts.StatusCardTemplate
import ee.schimke.cadence.podcasts.StatusCardValues
import ee.schimke.cadence.testing.PlatformPlayer
import ee.schimke.cadence.testing.PlatformPlayer.Companion.ANDROID_17
import ee.schimke.livery.client.BindResult
import ee.schimke.livery.client.ContractBinder
import ee.schimke.livery.instantiate.InstantiateResult
import ee.schimke.livery.instantiate.TemplateInstantiator
import ee.schimke.livery.protocol.Contract
import ee.schimke.livery.widgets.launcher.LiveryLauncherWidgetProvider
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import okio.ByteString.Companion.toByteString
import org.robolectric.RuntimeEnvironment

/** Home's status card designs, instantiated with each example, on the platform's own player. */
val StatusCardPlatformTest by testSuite {
  robolectricTestSuite<StatusCardPlatformTestContent>(
    "API $ANDROID_17",
    testConfig =
      TestConfig.robolectric {
        sdk = ANDROID_17
        qualifiers = "mdpi"
      },
  )
}

internal class StatusCardPlatformTestContent :
  RobolectricTestSuiteContent({
    val player = PlatformPlayer("StatusCardPlatformTest")
    val catalog = File(requireNotNull(System.getProperty("cadence.livery.dir")))
    val contract = Json {
      ignoreUnknownKeys = true
    }
      .decodeFromString(
        Contract.serializer(),
        File(catalog, "contracts/status-card.json").readText(),
      )
    val template =
      File(catalog, "designs/${StatusCardTemplate.SWIMMING_DESIGN}/in-app.rc")
        .readBytes()
        .toByteString()

    test("the contract has examples") { assertTrue(contract.examples.isNotEmpty()) }

    for ((name, example) in contract.examples) {
      test("example '$name' draws") {
        runBlocking {
          val bindings = (ContractBinder.bind(contract, example) as BindResult.Ok).bindings
          val out = TemplateInstantiator { _, _, _ ->
            null
          }
            .instantiate(template, bindings, 360, 198, maxBytes = 200_000, numericActions = true)
          assertTrue(out is InstantiateResult.Ok, "$out")
          player.widget(out.bytes.toByteArray(), 360, 198, name).assertDraws()
        }
      }
    }

    /** What Home binds, built from its own values, fits the contract and draws. */
    test("Home's values bind and draw") {
      runBlocking {
        val values =
          StatusCardValues(
            headline = "Ready to sync",
            attention = true,
            copied = "Last copy: 3 eps · 169m · 1 marked",
            available = "Ready: 3 eps · 139m",
            ready = true,
            battery = "50% · ~3h MP3 · ~4h 30m BT",
            source = null,
            extras =
              StatusCardExtras(
                buttons =
                  listOf(
                    StatusCardButton("sync", "Sync", primary = true),
                    StatusCardButton("download", "Download"),
                  ),
                changes = "2 new",
                changeLines = listOf("+ Tides of the Pacific · 31m", "+ Lighthouses · 40m"),
                refresh = true,
              ),
            pool = StatusCardPool(swimming = false, standing = true, progress = -1f),
            colors = WidgetColors.Light,
          )
        val bound = ContractBinder.bind(contract, values.data())
        assertTrue(bound is BindResult.Ok, "Home's values don't fit the contract: $bound")
        val out = TemplateInstantiator { _, _, _ ->
          null
        }
          .instantiate(
            template,
            bound.bindings,
            360,
            250,
            maxBytes = 200_000,
            numericActions = true,
          )
        assertTrue(out is InstantiateResult.Ok, "$out")
        player.widget(out.bytes.toByteArray(), 360, 250, "home").assertDraws("Home's card")
        assertTrue(values.buttonFor("button_2")?.id == "download", "slot 2 is the second button")
      }
    }

    test("the template fits a launcher widget") {
      assertTrue(
        template.size <= LiveryLauncherWidgetProvider.DEFAULT_TEMPLATE_MAX_BYTES,
        "the template is ${template.size} bytes",
      )
    }

    /*
     * The card as a launcher widget: each example at a 4×2, 4×3 and 5×3 footprint, published as a
     * widget is, inside the launcher's budgets, with its taps as the numbered actions a launcher
     * reports and each one back to the contract's action name.
     */
    for ((name, example) in contract.examples) {
      for ((width, height) in listOf(312 to 152, 312 to 220, 420 to 260)) {
        test("example '$name' draws as a ${width}x$height launcher widget") {
          runBlocking {
            val bindings = (ContractBinder.bind(contract, example) as BindResult.Ok).bindings
            val out = TemplateInstantiator { _, _, _ ->
              null
            }
              .instantiate(
                template,
                bindings,
                width,
                height,
                maxBytes = HeadphoneControlsWidget.DOCUMENT_MAX_BYTES,
                numericActions = true,
              )
            assertTrue(out is InstantiateResult.Ok, "$out")
            assertTrue(
              out.actions.values.all { it in contract.actions },
              "taps ${out.actions.values}",
            )
            player
              .widget(out.bytes.toByteArray(), width, height, "launcher-$name-${width}x$height")
              .assertDraws()
          }
        }
      }
    }

    /**
     * Home's in-app card, produced by [StatusCardLivery] and painted by AndroidX's own player
     * (`CoreDocument` + `AndroidRemoteContext`, which `RemoteComposePlayer` drives): unlike a
     * launcher widget it does not go through `RcLauncherWidgets.remoteViews`, so [StatusCardLivery]
     * must bake layout spacing for the display itself or `RowLayout` / `ColumnLayout` leave NaN
     * heights that fail the pool canvas's `FloatExpression`s.
     */
    for (colors in listOf(WidgetColors.Light, WidgetColors.Dark)) {
      test(
        "the in-app card paints in AndroidX's player, ${if (colors.isDark) "dark" else "light"}",
      ) {
        runBlocking {
          val app = RuntimeEnvironment.getApplication()
          val livery = StatusCardLivery(WidgetLivery(app))
          val density = 3f
          val widthDp = 360
          val heightDp = 250
          val values =
            StatusCardValues(
              headline = "Ready to sync",
              attention = true,
              copied = "Last copy: 3 eps · 169m · 1 marked",
              available = "Ready: 3 eps · 139m",
              ready = true,
              battery = "50% · ~3h MP3 · ~4h 30m BT",
              source = "Swim Series · 1 min ago",
              extras =
                StatusCardExtras(
                  buttons =
                    listOf(
                      StatusCardButton("sync", "Sync", primary = true),
                      StatusCardButton("download", "Download"),
                    ),
                  changes = "2 new",
                  changeLines = listOf("+ Tides of the Pacific · 31m", "+ Lighthouses · 40m"),
                  refresh = true,
                  audioControls = true,
                ),
              pool = StatusCardPool(swimming = false, standing = true, progress = -1f),
              colors = colors,
            )
          val bytes =
            assertNotNull(
              livery.render(
                StatusCardTemplate.SWIMMING_DESIGN,
                values,
                widthDp,
                heightDp,
                density = density,
                fontScale = 1f,
              ),
              "rendered for dark=${colors.isDark}",
            )
          val widthPx = (widthDp * density).toInt()
          val heightPx = (heightDp * density).toInt()
          val document =
            CoreDocument().apply {
              initFromBuffer(RemoteComposeBuffer.fromInputStream(ByteArrayInputStream(bytes)))
            }
          val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
          val context =
            AndroidRemoteContext().apply {
              setAndroidContext(app)
              useCanvas(Canvas(bitmap))
              mWidth = widthPx.toFloat()
              mHeight = heightPx.toFloat()
              setDensity(density)
            }
          document.initializeContext(context)
          document.measure(context, 0f, widthPx.toFloat(), 0f, heightPx.toFloat())
          fun assertFiniteSizes(component: Component) {
            assertFalse(
              component.width.isNaN() || component.height.isNaN(),
              "NaN size on ${component.javaClass.simpleName}(${component.componentId}) for dark=${colors.isDark}",
            )
            for (op in component.mList) if (op is Component) assertFiniteSizes(op)
          }
          assertFiniteSizes(assertNotNull(document.rootLayoutComponent))
          document.paint(context, Theme.UNSPECIFIED)
          val pixels =
            IntArray(widthPx * heightPx).also {
              bitmap.getPixels(it, 0, widthPx, 0, 0, widthPx, heightPx)
            }
          assertTrue(pixels.any { it != 0 }, "painted pixels for dark=${colors.isDark}")
        }
      }
    }
  })
