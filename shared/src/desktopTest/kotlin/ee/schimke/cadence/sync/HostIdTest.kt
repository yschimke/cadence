package ee.schimke.cadence.sync

import de.infix.testBalloon.framework.core.TestConfig
import de.infix.testBalloon.framework.core.testScope
import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.data.SettingsStore
import ee.schimke.cadence.datastore.proto.Settings
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow

val HostIdTest by
  testSuite(testConfig = TestConfig.testScope(isEnabled = false)) {
    test("generates once and persists") {
      val store = HostIdStore()
      val host = HostId(store)
      val first = host.get()
      assertTrue(first.isNotBlank(), "generated host id must not be blank")
      val second = host.get()
      assertEquals(first, second, "second call returns the same id")
      assertEquals(first, store.data.value.host_id, "id is persisted in settings")
    }

    test("honours existing value") {
      val store = HostIdStore()
      store.updateData { it.copy(host_id = "pre-existing") }
      assertEquals("pre-existing", HostId(store).get())
    }
  }

private class HostIdStore : SettingsStore {
  override val data = MutableStateFlow(Settings())

  override suspend fun updateData(transform: suspend (Settings) -> Settings): Settings =
    transform(data.value).also { data.value = it }
}
