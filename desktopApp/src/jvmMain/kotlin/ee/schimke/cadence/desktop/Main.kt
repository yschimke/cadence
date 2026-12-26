package ee.schimke.cadence.desktop

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.input.key.*
import androidx.compose.ui.res.loadImageBitmap
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.*
import ee.schimke.cadence.DesktopNavigation
import ee.schimke.cadence.DesktopSection
import ee.schimke.cadence.DesktopServices
import ee.schimke.cadence.PortableApp
import ee.schimke.cadence.devices.DesktopOpenOnConnect
import ee.schimke.cadence.platform.LocalOpenOnConnect
import ee.schimke.cadence.sync.google.OAuthConfig
import ee.schimke.cadence.theme.DesktopStyle
import java.awt.Desktop
import java.awt.Dimension
import java.awt.EventQueue
import java.awt.Toolkit
import java.awt.desktop.AppReopenedListener
import java.nio.file.Path

/** The X11 WM_CLASS, matched by `StartupWMClass` in the AUR package's `cadence-desktop.desktop`. */
private const val WM_CLASS = "cadence-desktop"

fun main() {
  val isMac = System.getProperty("os.name").contains("Mac")
  if (isMac) {
    System.setProperty("apple.laf.useScreenMenuBar", "true")
    System.setProperty("apple.awt.application.name", "Cadence")
  }
  val instance =
    SingleInstance(Path.of(System.getProperty("user.home"), ".cadence", "running.sock"))
  if (!instance.claim()) return
  nameX11WindowClass()
  val icon =
    BitmapPainter(
      checkNotNull(Thread.currentThread().contextClassLoader.getResourceAsStream("cadence.png"))
        .use(::loadImageBitmap),
    )
  application {
    val services = remember { DesktopServices(bundledOAuth = bundledGoogleOAuth()) }
    DisposableEffect(services) { onDispose { services.close() } }
    DisposableEffect(instance) { onDispose { instance.close() } }
    val openOnConnect = remember { DesktopOpenOnConnect.create() }
    val navigation = remember { DesktopNavigation() }
    val state = rememberWindowState(width = 1200.dp, height = 850.dp)
    var visible by remember { mutableStateOf(true) }
    var beforeFullscreen by remember { mutableStateOf(WindowPlacement.Floating) }
    var beforeFullscreenSize by remember { mutableStateOf(state.size) }
    var beforeFullscreenPosition by remember { mutableStateOf(state.position) }
    fun toggleFullscreen() {
      if (state.placement == WindowPlacement.Fullscreen) {
        state.placement = beforeFullscreen
        state.size = beforeFullscreenSize
        state.position = beforeFullscreenPosition
      } else {
        beforeFullscreen = state.placement
        beforeFullscreenSize = state.size
        beforeFullscreenPosition = state.position
        state.placement = WindowPlacement.Fullscreen
      }
    }
    Window(
      onCloseRequest = { if (isMac) visible = false else exitApplication() },
      title = "Cadence",
      icon = icon,
      state = state,
      visible = visible,
      onPreviewKeyEvent = { event ->
        val command = if (isMac) null else windowCommand(event)
        when (command) {
          null -> false
          is WindowCommand.Open -> true.also { navigation.select(command.section) }
          WindowCommand.FullScreen -> true.also { toggleFullscreen() }
          WindowCommand.Quit -> true.also { exitApplication() }
        }
      },
    ) {
      DisposableEffect(window) {
        window.minimumSize = Dimension(800, 600)
        fun show() {
          visible = true
          state.isMinimized = false
          window.toFront()
        }
        instance.onAnotherStarted = { EventQueue.invokeLater { show() } }
        val desktop = if (isMac && Desktop.isDesktopSupported()) Desktop.getDesktop() else null
        val reopen = AppReopenedListener { show() }
        desktop?.addAppEventListener(reopen)
        if (desktop?.isSupported(Desktop.Action.APP_QUIT_HANDLER) == true) {
          desktop.setQuitHandler { _, response ->
            response.cancelQuit()
            exitApplication()
          }
        }
        onDispose {
          instance.onAnotherStarted = {}
          desktop?.removeAppEventListener(reopen)
          if (desktop?.isSupported(Desktop.Action.APP_QUIT_HANDLER) == true)
            desktop.setQuitHandler(null)
        }
      }
      // The macOS menu bar is the system's. Elsewhere it would be drawn by Swing inside the
      // window, so the same commands are keyboard shortcuts only (see onPreviewKeyEvent).
      if (isMac)
        MenuBar {
          Menu("Go") {
            DesktopSection.entries.forEach { section ->
              Item(
                section.label,
                shortcut = section.menuShortcut(isMac = true),
                onClick = { navigation.select(section) },
              )
            }
          }
          Menu("Window") {
            CheckboxItem(
              "Full Screen",
              checked = state.placement == WindowPlacement.Fullscreen,
              shortcut = KeyShortcut(Key.F, ctrl = true, meta = true),
              onCheckedChange = { toggleFullscreen() },
            )
            Item(
              "Minimize",
              shortcut = KeyShortcut(Key.M, meta = true),
              onClick = { state.isMinimized = true },
            )
          }
        }
      CompositionLocalProvider(LocalOpenOnConnect provides openOnConnect) {
        PortableApp(
          services.metroViewModelFactory,
          navigation,
          DesktopStyle(interFont, darkTheme = rememberSystemInDarkTheme()),
        )
      }
    }
  }
}

private val DesktopSection.key: Key
  get() =
    when (this) {
      DesktopSection.Library -> Key.One
      DesktopSection.Episodes -> Key.Two
      DesktopSection.Devices -> Key.Three
      DesktopSection.Sources -> Key.Four
      DesktopSection.Transfers -> Key.Five
      DesktopSection.CloudBackup -> Key.Six
      DesktopSection.Settings -> Key.Seven
    }

internal fun DesktopSection.menuShortcut(isMac: Boolean): KeyShortcut =
  KeyShortcut(key, ctrl = !isMac, meta = isMac)

/** What a key press asks of the window on Linux and Windows, which have no menu bar. */
internal sealed interface WindowCommand {
  data class Open(val section: DesktopSection) : WindowCommand

  data object FullScreen : WindowCommand

  data object Quit : WindowCommand
}

internal fun windowCommand(event: KeyEvent): WindowCommand? =
  if (event.type != KeyEventType.KeyDown) null
  else
    windowCommand(
      event.key,
      ctrl = event.isCtrlPressed,
      otherModifier = event.isAltPressed || event.isShiftPressed || event.isMetaPressed,
    )

internal fun windowCommand(key: Key, ctrl: Boolean, otherModifier: Boolean): WindowCommand? =
  when {
    otherModifier -> null
    !ctrl -> WindowCommand.FullScreen.takeIf { key == Key.F11 }
    key == Key.Q -> WindowCommand.Quit
    else -> DesktopSection.entries.firstOrNull { it.key == key }?.let(WindowCommand::Open)
  }

/** Inter, shipped with the app so it looks the same whatever fonts the system has. */
private val interFont =
  FontFamily(
    Font("fonts/Inter-Regular.otf", FontWeight.Normal),
    Font("fonts/Inter-Medium.otf", FontWeight.Medium),
    Font("fonts/Inter-SemiBold.otf", FontWeight.SemiBold),
  )

/**
 * Returns the credentials baked in at build time, or null when the gradle properties were empty.
 */
private fun bundledGoogleOAuth(): OAuthConfig? {
  val id = BuildConfig.GOOGLE_CLIENT_ID
  val secret = BuildConfig.GOOGLE_CLIENT_SECRET
  if (id.isBlank() || secret.isBlank()) return null
  return OAuthConfig(clientId = id, clientSecret = secret)
}

/**
 * AWT names every window's class after the main class (`ee-schimke-cadence-desktop-MainKt`), so
 * docks and taskbars can't match the window to its launcher. Must run before the first window.
 * Needs `--add-opens=java.desktop/sun.awt.X11=ALL-UNNAMED`, which the Linux build passes.
 */
private fun nameX11WindowClass() {
  val toolkit = Toolkit.getDefaultToolkit()
  if (toolkit.javaClass.name != "sun.awt.X11.XToolkit") return
  toolkit.javaClass.getDeclaredField("awtAppClassName").apply {
    isAccessible = true
    set(toolkit, WM_CLASS)
  }
}
