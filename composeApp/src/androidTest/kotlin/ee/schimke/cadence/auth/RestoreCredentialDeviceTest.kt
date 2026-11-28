package ee.schimke.cadence.auth

import android.app.KeyguardManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Google Play's zero-tap sign-in restoration: the credential vault's data key is escrowed in
 * Credential Manager's Restore Credentials, and a restored phone (the vault file back from the
 * backup, the wrapped key in `noBackupFilesDir` gone) reads its secrets without signing in again.
 */
@RunWith(AndroidJUnit4::class)
class RestoreCredentialDeviceTest {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private val escrow = CredentialManagerRestoreKeyEscrow(context)

  @Before
  fun clean() = runBlocking {
    escrow.clear()
    vaultFiles().forEach(File::delete)
  }

  @After fun tearDown() = clean()

  @Test
  fun escrowRoundTrips() = runBlocking {
    assertEquals(RestoreKeyEscrow.Recovery.None, escrow.recover())

    val key = ByteArray(CredentialVault.DATA_KEY_BYTES) { it.toByte() }
    val stored = escrow.store(key)
    assertNotEquals(RestoreKeyEscrow.Stored.FAILED, stored)

    val recovered = escrow.recover()
    assertTrue("recovered $recovered", recovered is RestoreKeyEscrow.Recovery.Found)
    assertArrayEquals(key, (recovered as RestoreKeyEscrow.Recovery.Found).key)

    escrow.clear()
    assertEquals(RestoreKeyEscrow.Recovery.None, escrow.recover())
  }

  /**
   * Restore Credentials backs a key up to the cloud only with end-to-end encryption, which needs a
   * screen lock: without one the key is escrowed for device-to-device transfer alone, and with one
   * (and Google backup on) for the cloud too. Run it both ways in the simulator with and without
   * `--screen-lock`.
   */
  @Test
  fun escrowsToTheCloudOnlyWithAScreenLock() = runBlocking {
    val locked = context.getSystemService(KeyguardManager::class.java).isDeviceSecure
    val stored = escrow.store(ByteArray(CredentialVault.DATA_KEY_BYTES) { 7 })
    assertEquals(
      "screen lock: $locked",
      if (locked) RestoreKeyEscrow.Stored.CLOUD else RestoreKeyEscrow.Stored.DEVICE_ONLY,
      stored,
    )
    assertTrue(escrow.recover() is RestoreKeyEscrow.Recovery.Found)
  }

  @Test
  fun restoredPhoneIsStillSignedIn() = runBlocking {
    AndroidCredentialVault.create(context, escrow)
      .put(AndroidCredentialVault.PODCASTS_SLOT, "refresh-token")

    // A new phone: the backup brings filesDir back, but not noBackupFilesDir.
    File(context.noBackupFilesDir, AndroidCredentialVault.DATA_KEY_FILE_NAME).delete()
    File(context.noBackupFilesDir, AndroidCredentialVault.ESCROWED_FILE_NAME).delete()

    val restored = AndroidCredentialVault.create(context, escrow)
    assertEquals("refresh-token", restored.get(AndroidCredentialVault.PODCASTS_SLOT))
  }

  @Test
  fun signingOutForgetsTheEscrow() = runBlocking {
    val vault = AndroidCredentialVault.create(context, escrow)
    vault.put(AndroidCredentialVault.PODCASTS_SLOT, "refresh-token")
    vault.clear(AndroidCredentialVault.PODCASTS_SLOT)
    assertEquals(RestoreKeyEscrow.Recovery.None, escrow.recover())
  }

  private fun vaultFiles() =
    listOf(
      File(context.filesDir, AndroidCredentialVault.VAULT_FILE_NAME),
      File(context.noBackupFilesDir, AndroidCredentialVault.DATA_KEY_FILE_NAME),
      File(context.noBackupFilesDir, AndroidCredentialVault.ESCROWED_FILE_NAME),
    )
}
