package ee.schimke.cadence.widgets

import de.infix.testBalloon.framework.core.testSuite
import ee.schimke.cadence.bluetooth.BluetoothState
import ee.schimke.cadence.bluetooth.ConnectedDevice
import ee.schimke.cadence.bluetooth.EqualizerPreset
import ee.schimke.cadence.bluetooth.MediaInfo
import ee.schimke.cadence.bluetooth.PlayableEpisode
import ee.schimke.cadence.bluetooth.PlaybackOrder
import ee.schimke.cadence.bluetooth.WorkingMode
import ee.schimke.cadence.bluetooth.batterySummary
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

val HeadphoneWidgetStateTest by testSuite {
  test("estimates are scoped to open swim and invalid levels are omitted") {
    assertEquals("50% · ~3h MP3 · ~4h 30m BT", openSwim.copy(batteryPercent = 50).batterySummary())
    assertNull(openSwim.copy(batteryPercent = 101).batterySummary())
    assertEquals("50% battery", openSwim.copy(name = "Other", batteryPercent = 50).batterySummary())
  }

  test("mp3 title says what is happening not the device name") {
    assertEquals("Playing from headphones", mp3(playing = true).title)
    assertEquals("Paused", mp3(playing = false).title)
    assertEquals("Headphone MP3 player", mp3().title)
    assertEquals("Playing", mp3(playing = true).shortTitle)
    listOf(mp3(true), mp3(false), mp3()).forEach { state ->
      assertFalse("OpenSwim" in state.title)
      assertFalse("OpenSwim" in state.detail.orEmpty())
      assertFalse("OpenSwim" in state.extra.orEmpty())
    }
  }

  test("mp3 detail is battery and extra is settings including order") {
    val state = mp3(playing = true)
    assertEquals("78% · ~4h 45m MP3 · ~7h BT", state.detail)
    assertEquals("Shuffle · Swimming EQ · Volume 56%", state.extra)
  }

  test("mp3 never shows the phones media session") {
    val state = mp3(playing = true)
    listOf(state.title, state.detail, state.extra).forEach {
      assertFalse("Phone" in it.orEmpty(), "MP3 mode showed phone media: $it")
    }
  }

  test("mp3 toggle follows acknowledged headset playback") {
    assertEquals(
      listOf(
        HeadphoneWidgetAction.Previous,
        HeadphoneWidgetAction.Play,
        HeadphoneWidgetAction.Next,
      ),
      mp3().transport,
    )
    assertEquals(HeadphoneWidgetAction.Pause, mp3(playing = true).transport[1])
    assertEquals(HeadphoneWidgetAction.SwitchToBluetooth, mp3().modeSwitch)
    assertTrue(mp3().showWater)
  }

  test("bluetooth leads with the track") {
    val state =
      HeadphoneWidgetState.from(BluetoothState(connectedDevice = openSwim, mediaInfo = phoneMedia))
    assertEquals("Phone episode", state.title)
    assertEquals("Phone podcast", state.detail)
    assertEquals("Bluetooth · 78% · ~4h 45m MP3 · ~7h BT", state.extra)
    assertEquals(HeadphoneWidgetAction.Pause, state.transport[1])
    assertEquals(HeadphoneWidgetAction.SwitchToMp3, state.modeSwitch)
    assertFalse(state.showWater)
  }

  test("another headset is named but gets no mode switch") {
    val state =
      HeadphoneWidgetState.from(
        BluetoothState(
          connectedDevice = openSwim.copy(name = "Other buds", batteryPercent = null),
          workingMode = WorkingMode.Mp3,
          equalizer = EqualizerPreset.Vocal,
        ),
      )
    assertEquals("Nothing playing", state.title)
    assertEquals("Other buds", state.extra)
    assertNull(state.modeSwitch)
    assertEquals(HeadphoneWidgetAction.Play, state.transport[1])
  }

  test("disconnected says so and what the buttons control") {
    val idle = HeadphoneWidgetState.from(BluetoothState())
    assertEquals("Headphones not connected", idle.title)
    assertNull(idle.detail)
    val phonePlaying = HeadphoneWidgetState.from(BluetoothState(mediaInfo = phoneMedia))
    assertEquals("On phone: Phone episode", phonePlaying.detail)
    val queued =
      HeadphoneWidgetState.from(
        BluetoothState(
          playableEpisodes =
            listOf(PlayableEpisode("ep-1", "Queued episode", "Daily Show", "Pocket Casts")),
        ),
      )
    assertEquals("Pocket Casts: Queued episode", queued.detail)
  }

  test("wire names round trip") {
    HeadphoneWidgetAction.entries.forEach {
      assertEquals(it, HeadphoneWidgetAction.fromWire(it.wireName))
    }
    assertNull(HeadphoneWidgetAction.fromWire("unknown"))
  }

  test("two by one keeps only essential controls") {
    val layout = HeadphoneWidgetLayout.of(mp3(), widthDp = 144, heightDp = 84)
    assertTrue(layout.singleRow)
    assertFalse(layout.showTitle)
    assertEquals(listOf(HeadphoneWidgetAction.Play, HeadphoneWidgetAction.Next), layout.transport)
    assertFalse(layout.showModeSwitch)
  }

  test("narrow single row uses short title") {
    assertTrue(HeadphoneWidgetLayout.of(mp3(), widthDp = 232, heightDp = 72).shortTitle)
    assertFalse(HeadphoneWidgetLayout.of(mp3(), 392, 72).shortTitle)
  }

  test("wide single row shows title beside transport") {
    val layout = HeadphoneWidgetLayout.of(mp3(), widthDp = 360, heightDp = 84)
    assertTrue(layout.showTitle)
    assertFalse(layout.showDetail)
    assertEquals(3, layout.transport.size)
  }

  test("detail before extra as height grows") {
    val fourByTwo = HeadphoneWidgetLayout.of(mp3(), widthDp = 300, heightDp = 168)
    assertTrue(fourByTwo.showDetail)
    assertFalse(fourByTwo.showExtra)
    assertTrue(fourByTwo.showModeSwitch)
    assertTrue(HeadphoneWidgetLayout.of(mp3(), 300, 252).showExtra)
  }

  test("narrow tall drops detail to avoid clipping battery line") {
    val threeByTwo = HeadphoneWidgetLayout.of(mp3(), widthDp = 232, heightDp = 152)
    assertFalse(threeByTwo.singleRow)
    assertFalse(threeByTwo.showDetail)
    assertTrue(HeadphoneWidgetLayout.of(mp3(), widthDp = 312, heightDp = 152).showDetail)
  }

  test("narrow tall drops mode switch before transport") {
    val layout = HeadphoneWidgetLayout.of(mp3(), widthDp = 200, heightDp = 168)
    assertFalse(layout.showModeSwitch)
    assertEquals(3, layout.transport.size)
  }
}

private val openSwim =
  ConnectedDevice("OpenSwim Pro", "00:11:22:33:44:55", listOf("A2DP"), batteryPercent = 78)

private val phoneMedia =
  MediaInfo(
    title = "Phone episode",
    artist = "Phone podcast",
    album = null,
    playing = true,
    durationMs = null,
    positionMs = null,
    packageName = "player",
  )

private fun mp3(playing: Boolean? = null) =
  HeadphoneWidgetState.from(
    BluetoothState(
      connectedDevice = openSwim,
      workingMode = WorkingMode.Mp3,
      mediaInfo = phoneMedia,
      equalizer = EqualizerPreset.Swimming,
      playbackOrder = PlaybackOrder.Shuffle,
      headsetVolumePercent = 56,
      headsetPlaying = playing,
    ),
  )
