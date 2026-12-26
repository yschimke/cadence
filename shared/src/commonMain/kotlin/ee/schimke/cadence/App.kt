package ee.schimke.cadence

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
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
import ee.schimke.cadence.devices.rememberEjectUsb
import ee.schimke.cadence.devices.rememberFileExplorerOpenLauncher
import ee.schimke.cadence.devices.showLatest
import ee.schimke.cadence.files.DeviceFilesScreen
import ee.schimke.cadence.home.HomeScreen
import ee.schimke.cadence.home.HomeViewModel
import ee.schimke.cadence.home.SyncConnectedHeadphones
import ee.schimke.cadence.home.rememberHeadphoneConnection
import ee.schimke.cadence.home.showSyncResult
import ee.schimke.cadence.home.volumeName
import ee.schimke.cadence.platform.Analytics
import ee.schimke.cadence.platform.LocalOpenOnConnect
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
fun App(
  desktopNavigation: DesktopNavigation? = null,
  onNavigation: suspend (NavController) -> Unit = {},
) {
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
    AppContent(desktopNavigation, onNavigation)
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun AppContent(
  desktopNavigation: DesktopNavigation?,
  onNavigation: suspend (NavController) -> Unit,
) {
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
  LocalOpenOnConnect.current?.let { openOnConnect ->
    LaunchedEffect(openOnConnect, podcastState.target) {
      if (podcastState.target.isNotBlank()) openOnConnect.refresh(podcastState.target)
    }
  }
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

  // One model for the sidebar and Home, so folders are only read once.
  val homeModel = if (desktopNavigation != null) metroViewModel<HomeViewModel>() else null
  val entries = homeModel?.let { libraryEntries(it.collectState().value, podcastState) }.orEmpty()
  val folderSyncRunning =
    homeModel?.folderSyncRunning?.collectAsStateWithLifecycle(initialValue = false)?.value ?: false

  val entry by navController.currentBackStackEntryAsState()
  val motionScheme = MaterialTheme.motionScheme
  Row(Modifier.fillMaxSize()) {
    if (desktopNavigation != null && homeModel != null)
      DesktopLibrarySidebar(
        desktopNavigation,
        entries,
        podcastState.target,
        // Ejecting mid-copy would cut off its files.
        canEject = !podcastBusy && !folderSyncRunning,
        snackbar = syncSnackbar,
      )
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
            viewModel = homeModel ?: metroViewModel(),
            desktopPane = desktopNavigation?.let { shownPane(it.pane, entries) },
          )
        }
        composable<Podcasts> {
          Page(desktopNavigation != null) {
            PodcastScreen(
              podcasts,
              onChangeSource = { navController.navigate(AddPodcasts) },
              snackbar = syncSnackbar,
            )
          }
        }
        composable<CloudSync> { Page(desktopNavigation != null) { CloudSyncScreen(podcasts) } }
        composable<AddPodcasts> {
          Page(desktopNavigation != null) {
            AddPodcastsScreen(
              podcasts,
              onDone = { navController.popBackStack(Home, inclusive = false) },
            )
          }
        }
        composable<Devices> {
          Page(desktopNavigation != null) {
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
        }
        composable<DeviceFiles> {
          DeviceFilesScreen(
            modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxSize(),
          )
        }
        composable<BluetoothControls> {
          Page(desktopNavigation != null) {
            BluetoothControlsScreen(
              modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxSize(),
            )
          }
        }
        composable<FileSync> {
          Page(desktopNavigation != null) {
            FileSyncScreen(
              modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxSize(),
              onClose = { navController.popBackStack() },
              onManage = { navController.navigate(ManageSync) },
            )
          }
        }
        composable<Settings> {
          Page(desktopNavigation != null) {
            SettingsScreen(
              modifier = Modifier.background(MaterialTheme.colorScheme.background).fillMaxSize(),
              headphoneTarget = podcastState.target,
            )
          }
        }
        composable<ManageSync> {
          Page(desktopNavigation != null) {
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
  // After NavHost, which gives the controller its destinations.
  LaunchedEffect(navController) { onNavigation(navController) }
}

/** The sidebar's Library group: the playlist, new releases to triage, then each folder. */
internal fun libraryEntries(
  state: HomeViewModel.UiState,
  podcasts: LocalPodcastState,
): List<LibraryEntry> = buildList {
  podcasts.library.playlist?.let {
    add(LibraryEntry(LibraryPane.Playlist, it.name, it.episodes.size))
  }
  val fresh = if (podcasts.showFresh) podcasts.freshToReview.size else 0
  if (fresh > 0) add(LibraryEntry(LibraryPane.NewReleases, "New releases", fresh))
  state.sources.forEach {
    add(LibraryEntry(LibraryPane.Folder(it.id), it.name, state.contents[it.id]?.items?.size))
  }
}

@Composable
private fun DesktopLibrarySidebar(
  navigation: DesktopNavigation,
  entries: List<LibraryEntry>,
  target: String,
  canEject: Boolean,
  snackbar: SnackbarHostState,
) {
  val scope = rememberCoroutineScope()
  val eject =
    rememberEjectUsb(listOf(target)) { message -> scope.launch { snackbar.showLatest(message) } }
  DesktopSidebar(
    navigation,
    entries,
    headphones = volumeName(target),
    onEject =
      eject
        ?.takeIf { canEject }
        ?.let {
          {
            // The library shows how the eject went.
            navigation.select(DesktopSection.Library)
            it()
          }
        },
  )
}

/** Keeps forms and lists at a readable width in a desktop window; phones already are. */
@Composable
private fun Page(desktop: Boolean, content: @Composable () -> Unit) {
  if (desktop)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
      Box(Modifier.widthIn(max = 760.dp)) { content() }
    }
  else content()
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
