package ee.schimke.cadence

import androidx.lifecycle.ViewModelStore
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.composable
import androidx.navigation.createGraph
import de.infix.testBalloon.framework.core.testSuite
import kotlin.test.assertEquals
import kotlin.test.assertNull

val DesktopNavigationTest by testSuite {
  test("library does not restore a section opened from home content") {
    withNavigation {
      // Home's existing buttons navigate directly, without the desktop menu's popUpTo options.
      controller.navigate(Podcasts)
      assertEquals("Podcasts", screen())
      select(DesktopSection.Library)
      assertEquals("Home", screen())
      assertNull(controller.previousBackStackEntry)
    }
  }

  test("library does not restore the section being popped") {
    withNavigation {
      for (section in DesktopSection.entries.filter { it != DesktopSection.Library }) {
        select(section)
        assertEquals(section.routeName, screen())
        select(DesktopSection.Library)
        assertEquals("Home", screen(), "Returning from $section must display Library")
        assertNull(controller.previousBackStackEntry)
      }
    }
  }

  test("returning to library preserves other sections saved state") {
    withNavigation {
      select(DesktopSection.Episodes)
      controller.currentBackStackEntry!!.savedStateHandle["episode-scroll"] = 42
      select(DesktopSection.Library)
      assertEquals("Home", screen())
      select(DesktopSection.Sources)
      select(DesktopSection.Episodes)
      assertEquals("Podcasts", screen())
      assertEquals(42, controller.currentBackStackEntry!!.savedStateHandle["episode-scroll"])
    }
  }
}

private class NavigationFixture(store: ViewModelStore) {
  private val navigator = ComposeNavigator()
  val controller =
    NavHostController().apply {
      setViewModelStore(store)
      navigatorProvider.addNavigator(navigator)
      graph =
        createGraph(startDestination = Home) {
          composable<Home> {}
          composable<Podcasts> {}
          composable<Devices> {}
          composable<ManageSync> {}
          composable<FileSync> {}
          composable<CloudSync> {}
          composable<Settings> {}
        }
    }

  fun select(section: DesktopSection) {
    val before = navigator.backStack.value
    controller.navigateDesktopSection(section)
    (before + navigator.backStack.value).forEach(navigator::onTransitionComplete)
  }

  fun screen() = screenName(controller.currentDestination!!.route!!)
}

private fun withNavigation(block: NavigationFixture.() -> Unit) {
  val store = ViewModelStore()
  try {
    NavigationFixture(store).block()
  } finally {
    store.clear()
  }
}
