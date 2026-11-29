package ee.schimke.cadence.auth

import android.app.KeyguardManager
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Google Play's zero-tap sign-in restoration: the credential vault's data key is escrowed in
 * Credential Manager's Restore Credentials, and a restored phone (the vault file back from the
 * backup, the wrapped key in `noBackupFilesDir` gone) reads its secrets without signing in again.
 *
 * Restore Credentials needs Google Play services 24.22 or later. A device with an older one (the
 * API 34 `google_apis` emulator image has 23.18) can't escrow at all, so it runs
 * [withoutRestoreCredentialsTheVaultStillWorks] instead of the escrow tests: there the app must
 * keep working and the user signs in again on a new phone.
 */
@RunWith(AndroidJUnit4::class)
class RestoreCredentialDeviceTest {
  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private val escrow = CredentialManagerRestoreKeyEscrow(context)

  /** The installed Play services' version code; -1 without Play services. */
  private val playServicesVersion: Long =
    try {
      context.packageManager.getPackageInfo(PLAY_SERVICES, 0).longVersionCode
    } catch (_: PackageManager.NameNotFoundException) {
      -1
    }

  private val restoreCredentialsSupported = playServicesVersion >= RESTORE_CREDENTIALS_MIN_VERSION

  /** The escrow tests' precondition, as Credential Manager checks it. */
  private fun assumeRestoreCredentials() =
    assumeTrue(
      "Restore Credentials needs Play services $RESTORE_CREDENTIALS_MIN_VERSION+, " +
        "found $playServicesVersion",
      restoreCredentialsSupported,
    )

  @Before
  fun clean() = runBlocking {
    escrow.clear()
    vaultFiles().forEach(File::delete)
  }

  @After fun tearDown() = clean()

  @Test
  fun escrowRoundTrips() = runBlocking {
    assumeRestoreCredentials()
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
   * screen lock: with one (and Google backup on) the escrow reaches the cloud. Without one the
   * escrow must still succeed: Play services refuses the cloud (E2eeUnavailableException) and the
   * key is escrowed for device-to-device transfer. Run it in the simulator both with and without
   * `--screen-lock`.
   */
  @Test
  fun escrowsToTheCloudWithAScreenLock() = runBlocking {
    assumeRestoreCredentials()
    val locked = context.getSystemService(KeyguardManager::class.java).isDeviceSecure
    val stored = escrow.store(ByteArray(CredentialVault.DATA_KEY_BYTES) { 7 })
    if (locked) {
      assertEquals(RestoreKeyEscrow.Stored.CLOUD, stored)
    } else {
      assertNotEquals("Escrowed without a screen lock", RestoreKeyEscrow.Stored.FAILED, stored)
    }
    assertTrue(escrow.recover() is RestoreKeyEscrow.Recovery.Found)
  }

  @Test
  fun restoredPhoneIsStillSignedIn() = runBlocking {
    assumeRestoreCredentials()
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
    assumeRestoreCredentials()
    val vault = AndroidCredentialVault.create(context, escrow)
    vault.put(AndroidCredentialVault.PODCASTS_SLOT, "refresh-token")
    vault.clear(AndroidCredentialVault.PODCASTS_SLOT)
    assertEquals(RestoreKeyEscrow.Recovery.None, escrow.recover())
  }

  /**
   * Play services too old for Restore Credentials: the escrow fails without throwing, the vault
   * still keeps the user signed in on this phone, and on a restored phone the secrets the escrow
   * can't open are kept (pending) rather than dropped, so a Play services update can still recover
   * them.
   */
  @Test
  fun withoutRestoreCredentialsTheVaultStillWorks() = runBlocking {
    assumeFalse(
      "Play services $playServicesVersion has Restore Credentials",
      restoreCredentialsSupported,
    )
    assertEquals(
      RestoreKeyEscrow.Stored.FAILED,
      escrow.store(ByteArray(CredentialVault.DATA_KEY_BYTES) { 1 }),
    )
    assertEquals(RestoreKeyEscrow.Recovery.Unavailable, escrow.recover())

    val vault = AndroidCredentialVault.create(context, escrow)
    vault.put(AndroidCredentialVault.PODCASTS_SLOT, "refresh-token")
    assertEquals("refresh-token", vault.get(AndroidCredentialVault.PODCASTS_SLOT))

    // A new phone: nothing escrowed the key, so the secret can't be read yet, but it is kept.
    File(context.noBackupFilesDir, AndroidCredentialVault.DATA_KEY_FILE_NAME).delete()
    File(context.noBackupFilesDir, AndroidCredentialVault.ESCROWED_FILE_NAME).delete()
    val restored = AndroidCredentialVault.create(context, escrow)
    assertEquals(
      CredentialVault.Lookup.Pending,
      restored.lookup(AndroidCredentialVault.PODCASTS_SLOT),
    )
  }

  private fun vaultFiles() =
    listOf(
      File(context.filesDir, AndroidCredentialVault.VAULT_FILE_NAME),
      File(context.noBackupFilesDir, AndroidCredentialVault.DATA_KEY_FILE_NAME),
      File(context.noBackupFilesDir, AndroidCredentialVault.ESCROWED_FILE_NAME),
    )

  private companion object {
    const val PLAY_SERVICES = "com.google.android.gms"

    /** Google Play services 24.22: Restore Credentials' minimum, as androidx.credentials checks. */
    const val RESTORE_CREDENTIALS_MIN_VERSION = 242_200_000L
  }
}
