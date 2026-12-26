package ee.schimke.cadence

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

/** Desktop destinations share the same commands between the sidebar and the keyboard. */
enum class DesktopSection(
  val label: String,
  internal val routeName: String,
  val icon: ImageVector,
) {
  Library("Library", "Home", Icons.Default.LibraryMusic),
  Episodes("Episodes", "Podcasts", Icons.AutoMirrored.Filled.QueueMusic),
  Devices("Devices", "Devices", Icons.Default.Usb),
  Sources("Sources", "ManageSync", Icons.Default.Folder),
  Transfers("Transfers", "FileSync", Icons.Default.Sync),
  CloudBackup("Cloud backup", "CloudSync", Icons.Default.Cloud),
  Settings("Settings", "Settings", Icons.Default.Settings),
}

/** What the desktop library lists: each is a row in the sidebar's Library group. */
sealed interface LibraryPane {
  data object Playlist : LibraryPane

  data object NewReleases : LibraryPane

  data class Folder(val id: String) : LibraryPane
}

/** A row in the sidebar's Library group. */
data class LibraryEntry(val pane: LibraryPane, val label: String, val count: Int? = null)

/** [chosen] while it is still listed, else the first entry: its folder may have been removed. */
internal fun shownPane(chosen: LibraryPane, entries: List<LibraryEntry>): LibraryPane =
  chosen.takeIf { pane -> entries.any { it.pane == pane } }
    ?: entries.firstOrNull()?.pane
    ?: LibraryPane.Playlist

class DesktopNavigation {
  var activeSection by mutableStateOf(DesktopSection.Library)
    internal set

  internal var request by mutableStateOf(0L to DesktopSection.Library)
    private set

  internal var pane by mutableStateOf<LibraryPane>(LibraryPane.Playlist)
    private set

  fun select(section: DesktopSection) {
    request = request.first + 1 to section
  }

  internal fun open(pane: LibraryPane) {
    this.pane = pane
    select(DesktopSection.Library)
  }
}

internal fun NavController.navigateDesktopSection(section: DesktopSection) {
  val route: Any =
    when (section) {
      DesktopSection.Library -> Home
      DesktopSection.Episodes -> Podcasts
      DesktopSection.Devices -> Devices
      DesktopSection.Sources -> ManageSync
      DesktopSection.Transfers -> FileSync
      DesktopSection.CloudBackup -> CloudSync
      DesktopSection.Settings -> Settings
    }
  navigate(route) {
    launchSingleTop = true
    // Popped siblings can also be saved under Home; Library must not resurrect that stack.
    restoreState = section != DesktopSection.Library
    popUpTo(graph.startDestinationId) { saveState = true }
  }
}

@Composable
internal fun DesktopSidebar(
  navigation: DesktopNavigation,
  entries: List<LibraryEntry>,
  headphones: String?,
  onEject: (() -> Unit)?,
) {
  val active = navigation.activeSection
  val pane = shownPane(navigation.pane, entries)
  Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
    Column(Modifier.width(208.dp).fillMaxHeight().padding(10.dp)) {
      Column(
        Modifier.weight(1f).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        Text(
          "Cadence",
          style = MaterialTheme.typography.titleMedium,
          modifier = Modifier.padding(start = 10.dp, top = 6.dp),
        )
        SidebarGroup("Library")
        if (entries.isEmpty())
          SidebarItem(
            DesktopSection.Library.icon,
            DesktopSection.Library.label,
            active == DesktopSection.Library,
            { navigation.select(DesktopSection.Library) },
          )
        entries.forEach { entry ->
          SidebarItem(
            when (entry.pane) {
              LibraryPane.Playlist -> Icons.AutoMirrored.Filled.QueueMusic
              LibraryPane.NewReleases -> Icons.Default.NewReleases
              is LibraryPane.Folder -> Icons.Default.Folder
            },
            entry.label,
            // The playlist's options are a page of their own, still about the playlist.
            selected =
              active == DesktopSection.Library && entry.pane == pane ||
                active == DesktopSection.Episodes && entry.pane == LibraryPane.Playlist,
            onClick = { navigation.open(entry.pane) },
          ) {
            entry.count?.let {
              Text(
                "$it",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            }
          }
        }
        SectionItem(navigation, DesktopSection.Sources, "Manage sources", Icons.Default.Add)
        SidebarGroup("Headphones")
        SectionItem(
          navigation,
          DesktopSection.Devices,
          headphones ?: DesktopSection.Devices.label,
          Icons.Default.Headphones,
        ) {
          if (onEject != null)
            IconButton(onClick = onEject, Modifier.size(24.dp)) {
              Icon(
                Icons.Default.Eject,
                contentDescription = "Eject ${headphones ?: "headphones"}",
                Modifier.size(16.dp),
              )
            }
        }
        SectionItem(navigation, DesktopSection.Transfers)
      }
      SectionItem(navigation, DesktopSection.CloudBackup)
      Spacer(Modifier.height(2.dp))
      SectionItem(navigation, DesktopSection.Settings)
    }
  }
}

@Composable
private fun SectionItem(
  navigation: DesktopNavigation,
  section: DesktopSection,
  label: String = section.label,
  icon: ImageVector = section.icon,
  trailing: @Composable () -> Unit = {},
) {
  SidebarItem(
    icon,
    label,
    navigation.activeSection == section,
    { navigation.select(section) },
    trailing,
  )
}

@Composable
private fun SidebarGroup(label: String) {
  Text(
    label,
    style = MaterialTheme.typography.labelMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier.padding(start = 10.dp, top = 16.dp, bottom = 4.dp).semantics { heading() },
  )
}

@Composable
private fun SidebarItem(
  icon: ImageVector,
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  trailing: @Composable () -> Unit = {},
) {
  val colors = MaterialTheme.colorScheme
  Row(
    Modifier.fillMaxWidth()
      .height(32.dp)
      .clip(RoundedCornerShape(8.dp))
      .background(if (selected) colors.primary.copy(alpha = 0.14f) else Color.Transparent)
      .selectable(selected, role = Role.Tab, onClick = onClick)
      .padding(horizontal = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      icon,
      contentDescription = null,
      Modifier.size(18.dp),
      tint = if (selected) colors.primary else colors.onSurfaceVariant,
    )
    Text(
      label,
      Modifier.weight(1f),
      style =
        if (selected) MaterialTheme.typography.labelLarge else MaterialTheme.typography.bodyMedium,
      color = if (selected) colors.primary else colors.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
    trailing()
  }
}
