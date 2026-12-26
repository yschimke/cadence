@file:OptIn(ExperimentalUuidApi::class)

package ee.schimke.cadence.devices

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.ContributesIntoMap
import dev.zacsweers.metro.Inject
import dev.zacsweers.metrox.viewmodel.ViewModelKey
import ee.schimke.cadence.data.DevicesRepo
import ee.schimke.cadence.datastore.proto.Device
import ee.schimke.cadence.sync.SyncOrchestrator
import ee.schimke.cadence.usb.UsbDevice
import ee.schimke.cadence.usb.UsbManager
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import okio.Path

@ContributesIntoMap(AppScope::class)
@ViewModelKey(DevicesViewModel::class)
@Inject
class DevicesViewModel(
  private val devicesRepo: DevicesRepo,
  val usbManager: UsbManager,
  syncOrchestrator: SyncOrchestrator,
) : ViewModel() {
  /** While folders copy to the headphones, ejecting would cut them off. */
  val folderSyncRunning: Flow<Boolean> =
    syncOrchestrator.progress.map { it.running }.distinctUntilChanged()

  fun addDevice(path: Path, name: String = path.name) {
    viewModelScope.launch {
      devicesRepo.addDevice(
        Device(
          id = Uuid.random().toString(),
          name = name.ifBlank { "Device" },
          path = path.toString(),
        ),
      )
    }
  }

  fun forgetDevice(id: String) {
    viewModelScope.launch { devicesRepo.removeDevice(id) }
  }

  val uiState: StateFlow<UiState> =
    combine(devicesRepo.devices, usbManager.listDevices()) { devices, usbDevices ->
        UiState.Devices(devices.devices, usbDevices)
      }
      .stateIn(
        viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = UiState.Loading,
      )

  sealed interface UiState {
    data object Loading : UiState

    data class Devices(val devices: List<Device>, val usbDevices: List<UsbDevice>) : UiState
  }
}
