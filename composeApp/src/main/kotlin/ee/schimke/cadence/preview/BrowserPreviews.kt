package ee.schimke.cadence.preview

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import ee.schimke.cadence.BrowserFrame
import ee.schimke.cadence.devices.DevicesScreen
import ee.schimke.cadence.devices.DevicesViewModel
import ee.schimke.cadence.devices.UsbConnectionUi
import ee.schimke.cadence.home.HomeActions
import ee.schimke.cadence.home.HomeContent
import ee.schimke.cadence.home.HomeViewModel
import ee.schimke.cadence.podcasts.LocalPodcastState
import ee.schimke.cadence.usb.UsbConnection

// The browser and Wasmo app's screens, in the frame the browser build puts around them. Drawn by
// Android here, so what the page itself adds (its notices) isn't shown.

private const val WINDOW = "spec:width=1280dp,height=800dp,dpi=160"
private const val NARROW = "spec:width=400dp,height=800dp,dpi=320"

@Preview(name = "Browser — window", device = WINDOW)
@Preview(name = "Browser — narrow, dark", device = NARROW, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
internal fun BrowserHomeWelcomePreview() {
  BrowserFrame {
    HomeContent(
      state = HomeViewModel.UiState(),
      podcasts = LocalPodcastState(),
      actions = HomeActions(),
      modifier = Modifier.fillMaxSize(),
    )
  }
}

/** The drive was never opened: the browser can't see it, so the card offers to choose it. */
@Preview(name = "Browser — window", device = WINDOW)
@Preview(name = "Browser — narrow, dark", device = NARROW, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
internal fun BrowserHomeChooseDrivePreview() {
  BrowserFrame {
    HomeContent(
      state = HomeViewModel.UiState(),
      podcasts = PreviewFixtures.podcastState.copy(target = ""),
      actions = HomeActions(),
      canRefreshPodcasts = true,
      modifier = Modifier.fillMaxSize(),
    )
  }
}

/** A later visit: the browser dropped its access to the drive, so the card asks to open it. */
@Preview(name = "Browser — window", device = WINDOW)
@Preview(name = "Browser — narrow, dark", device = NARROW, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
internal fun BrowserHomeOpenDrivePreview() {
  BrowserFrame {
    HomeContent(
      state = HomeViewModel.UiState(),
      podcasts = PreviewFixtures.preparedPodcastState.copy(target = "browser:drive"),
      actions = HomeActions(),
      canRefreshPodcasts = true,
      headphonesConnected = false,
      modifier = Modifier.fillMaxSize(),
    )
  }
}

@Preview(name = "Browser — window", device = WINDOW)
@Preview(name = "Browser — narrow, dark", device = NARROW, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
internal fun BrowserStoragePreview() {
  BrowserFrame {
    DevicesScreen(
      uiState = DevicesViewModel.UiState.Devices(emptyList(), emptyList()),
      permissionCheck = {},
      onDeviceClick = null,
      usbConnection =
        UsbConnectionUi(
          UsbConnection(
            available = true,
            message =
              "Connect USB to check that the headphones are plugged in, then open their drive " +
                "with Add a folder.",
          ),
          connect = {},
        ),
    )
  }
}
