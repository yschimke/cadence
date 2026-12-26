package ee.schimke.cadence

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavController
import dev.zacsweers.metrox.viewmodel.LocalMetroViewModelFactory
import dev.zacsweers.metrox.viewmodel.MetroViewModelFactory
import ee.schimke.cadence.theme.CadenceDesktopTheme
import ee.schimke.cadence.theme.CadenceTheme
import ee.schimke.cadence.theme.DesktopStyle

/** Desktop/browser storage comes from mounted or selected folders, rather than Android apps. */
internal val LocalPortableHost = staticCompositionLocalOf { false }

/**
 * The browser build: nothing runs while its page is closed, and it can't see which drives are
 * plugged in, only the folders it was given.
 */
internal val LocalBrowserHost = staticCompositionLocalOf { false }

/** Desktop and browser have no wallpaper colours, so they use the Cadence brand scheme. */
@Composable
fun PortableApp(
  metroViewModelFactory: MetroViewModelFactory,
  desktopNavigation: DesktopNavigation? = null,
  desktopStyle: DesktopStyle? = null,
  /** Runs with the app's navigation while it shows, to tie it to the browser's history. */
  onNavigation: suspend (NavController) -> Unit = {},
) {
  val owner = remember {
    object : ViewModelStoreOwner {
      override val viewModelStore = ViewModelStore()
    }
  }
  DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
  CompositionLocalProvider(
    LocalPortableHost provides true,
    LocalMetroViewModelFactory provides metroViewModelFactory,
    LocalViewModelStoreOwner provides owner,
  ) {
    if (desktopStyle != null) CadenceDesktopTheme(desktopStyle) { App(desktopNavigation) }
    else BrowserFrame { App(desktopNavigation, onNavigation) }
  }
}

/** What the browser build puts around its screens; shared with their previews. */
@Composable
fun BrowserFrame(content: @Composable () -> Unit) {
  CompositionLocalProvider(LocalBrowserHost provides true) {
    CadenceTheme {
      // The page itself has no colour, and text outside a surface would be black in the dark.
      Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // A readable width in a wide window; phones already are.
        Box(contentAlignment = Alignment.TopCenter) {
          Box(Modifier.widthIn(max = 760.dp)) { content() }
        }
      }
    }
  }
}
