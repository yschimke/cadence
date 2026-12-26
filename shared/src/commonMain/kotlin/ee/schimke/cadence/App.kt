package ee.schimke.cadence

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.zacsweers.metrox.viewmodel.metroViewModel
import ee.schimke.cadence.bluetooth.BluetoothControlsScreen
import ee.schimke.cadence.developer.DeveloperMode
import ee.schimke.cadence.developer.DeveloperModeViewModel
import ee.schimke.cadence.developer.LocalDeveloperMode
import ee.schimke.cadence.devices.DevicesScreen
import ee.schimke.cadence.devices.rememberFileExplorerOpenLauncher
import ee.schimke.cadence.files.DeviceFilesScreen
import ee.schimke.cadence.home.HomeScreen
import ee.schimke.cadence.home.SyncConnectedHeadphones
import ee.schimke.cadence.home.rememberHeadphoneConnection
import ee.schimke.cadence.home.showSyncResult
import ee.schimke.cadence.platform.Analytics
import ee.schimke.cadence.podcasts.*
import ee.schimke.cadence.settings.AppSettings
import ee.schimke.cadence.settings.AppSettingsViewModel
import ee.schimke.cadence.settings.LocalAppSettings
import ee.schimke.cadence.settings.SettingsScreen
import ee.schimke.cadence.sync.FileSyncScreen
import ee.schimke.cadence.sync.ManageSyncScreen
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Composable
fun App(desktopNavigation: DesktopNavigation? = null) {
  val developerModel = metroViewModel<DeveloperModeViewModel>()
  val developerEnabled by developerModel.enabled.collectAsStateWithLifecycle()
  val developer =
    remember(developerEnabled) { DeveloperMode(developerEnabled, developerModel::setEnabled) }
  val settingsModel = metroViewModel<AppSettingsViewModel>()
  val headphoneControls by settingsModel.headphoneControls.collectAsStateWithLifecycle()
  val cardDesign by settingsModel.cardDesign.collectAsStateWithLifecycle()
  val settings =
    remember(headphoneControls, cardDesign) {
      AppSettings(
        headphoneControls,
        settingsModel::setHeadphoneControls,
        cardDesign,
        settingsModel::setCardDesign,
      )
    }
  CompositionLocalProvider(
    LocalDeveloperMode provides developer,
    LocalAppSettings provides settings,
  ) {
    AppContent(desktopNavigation)
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppContent(desktopNavigation: DesktopNavigation?) {
  val navController = rememberNavController()
  // One screen_view per destination: the route's type name, without its arguments.
  val destination by navController.currentBackStackEntryAsState()
  val screen = destination?.destination?.route?.let(::screenName)
  LaunchedEffect(screen) {
    screen?.let { Analytics.current.screen(it) }
    val section =
      DesktopSection.entries.firstOrNull { it.routeName == screen }
        ?: when (screen) {
          "AddPodcasts" -> DesktopSection.Episodes
          "DeviceFiles" -> DesktopSection.Devices
          else -> null
        }
    if (section != null) desktopNavigation?.activeSection = section
  }
  val screenLinks = LocalScreenLinks.current
  val linked = screenLinks?.pending
  LaunchedEffect(linked) {
    if (linked == null) return@LaunchedEffect
    screenLinks?.consume()
    if (linked == Home) navController.popBackStack(Home, inclusive = false)
    else navController.navigate(linked) { launchSingleTop = true }
  }
  LaunchedEffect(desktopNavigation?.request) {
    val section = desktopNavigation?.request?.second ?: return@LaunchedEffect
    navController.navigateDesktopSection(section)
  }
  val podcasts = rememberPodcastController()
  val scope = rememberCoroutineScope()
  val podcastState by podcasts.state.collectAsStateWithLifecycle()
  val podcastBusy by podcasts.busy.collectAsStateWithLifecycle()
  if (podcastState.target.isNotBlank()) AutomaticallyMatchHeadphones(podcastState.target)
  // Shown by Home and Episodes, the screens that sync.
  val syncSnackbar = remember { SnackbarHostState() }
  val chooseHeadphoneStorage = rememberFileExplorerOpenLauncher { _, path ->
    scope.launch {
      if (!podcasts.run { setTarget(path.toString()) })
        syncSnackbar.showSnackbar(podcasts.status.value)
    }
  }
  val headphoneConnection = rememberHeadphoneConnection(podcasts)
  SyncConnectedHeadphones(podcasts, headphoneConnection) { ok ->
    syncSnackbar.showSyncResult(podcasts, ok, chooseHeadphoneStorage)
  }

  val entry by navController.currentBackStackEntryAsState()
  val motionScheme = MaterialTheme.motionScheme
  Row(Modifier.fillMaxSize()) {
    if (desktopNavigation != null) DesktopSidebar(desktopNavigation)
    Column(Modifier.weight(1f).fillMaxSize()) {
      val nested =
        entry != null &&
          navController.previousBackStackEntry != null &&
          (desktopNavigation == null || DesktopSection.entries.none { it.routeName == screen })
      if (nested) {
        // Takes the status bar inset here, so screens below don't add it again.
        Surface(Modifier.fillMaxWidth()) {
          Row(
            Modifier.windowInsetsPadding(
              WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
            ),
          ) {
            IconButton(onClick = { navController.popBackStack() }) {
              Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
          }
        }
      }
      NavHost(
        navController,
        startDestination = Home,
        modifier =
          Modifier.weight(1f)
            .then(
              if (nested)
                Modifier.consumeWindowInsets(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
              else Modifier,
            ),
        enterTransition = {
          slideInHorizontally(motionScheme.defaultSpatialSpec()) { it / 6 } +
            fadeIn(motionScheme.defaultEffectsSpec())
        },
        exitTransition = {
          slideOutHorizontally(motionScheme.defaultSpatialSpec()) { -it / 12 } +
            fadeOut(motionScheme.fastEffectsSpec())
        },
        popEnterTransition = {
          slideInHorizontally(motionScheme.defaultSpatialSpec()) { -it / 12 } +
            fadeIn(motionScheme.defaultEffectsSpec())
        },
        popExitTransition = {
          scaleOut(motionScheme.defaultSpatialSpec(), targetScale = 0.92f) +
            fadeOut(motionScheme.fastEffectsSpec())
        },
      ) {
        composable<Home> {
          HomeScreen(
            podcasts = podcasts,
            headphonesConnected = headphoneConnection != null,
            snackbar = syncSnackbar,
            modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxSize(),
            onAddPodcasts = { navController.navigate(AddPodcasts) },
            onOpenPodcasts = { navController.navigate(Podcasts) },
            onCopyToHeadphones = { navController.navigate(FileSync) },
            onBluetoothControls = { navController.navigate(BluetoothControls) },
            onManageSources = { navController.navigate(ManageSync) },
            onSettings = { navController.navigate(Settings) },
            onFileExplorer = { navController.navigate(Devices) },
          )
        }
        composable<Podcasts> {
          PodcastScreen(
            podcasts,
            onChangeSource = { navController.navigate(AddPodcasts) },
            snackbar = syncSnackbar,
          )
        }
        composable<CloudSync> { CloudSyncScreen(podcasts) }
        composable<AddPodcasts> {
          AddPodcastsScreen(
            podcasts,
            onDone = { navController.popBackStack(Home, inclusive = false) },
          )
        }
        composable<Devices> {
          DevicesScreen(
            modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxSize(),
            podcastTarget = podcastState.target,
            copying = podcastBusy,
            // The raw file view is a diagnostic: only offered in developer mode.
            onDeviceClick =
              if (LocalDeveloperMode.current.enabled) {
                { navController.navigate(DeviceFiles(id = it.id)) }
              } else null,
          )
        }
        composable<DeviceFiles> {
          DeviceFilesScreen(
            modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxSize(),
          )
        }
        composable<BluetoothControls> {
          BluetoothControlsScreen(
            modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxSize(),
          )
        }
        composable<FileSync> {
          FileSyncScreen(
            modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxSize(),
            onClose = { navController.popBackStack() },
            onManage = { navController.navigate(ManageSync) },
          )
        }
        composable<Settings> {
          SettingsScreen(
            modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxSize(),
          )
        }
        composable<ManageSync> {
          ManageSyncScreen(
            podcastSource = podcastState.library.playlist?.name,
            onOpenPodcasts = { navController.navigate(Podcasts) },
            modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxSize(),
            onAddPodcasts = { navController.navigate(AddPodcasts) },
            onCloudBackup = { navController.navigate(CloudSync) },
          )
        }
      }
    }
  }
}

@Serializable data object Home

@Serializable data object Devices

@Serializable data class DeviceFiles(val id: String)

@Serializable data object BluetoothControls

@Serializable data object FileSync

@Serializable data object ManageSync

@Serializable data object Settings

@Serializable data object Podcasts

@Serializable data object CloudSync

@Serializable data object AddPodcasts

/**
 * `ee.schimke.cadence.DeviceFiles/{id}?x={x}` → `DeviceFiles`: no arguments, which can be personal.
 */
internal fun screenName(route: String): String =
  route.substringBefore('/').substringBefore('?').substringAfterLast('.')
