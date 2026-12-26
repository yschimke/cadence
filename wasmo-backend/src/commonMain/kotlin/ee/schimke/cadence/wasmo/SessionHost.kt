package ee.schimke.cadence.wasmo

import wit.wasmo.http.v0_1_0.HttpService

/**
 * What keeping a Pocket Casts sign-in needs that Wasmo doesn't offer apps yet. Everything else here
 * uses only Wasmo's own interfaces, so on a host without this, settings still work and
 * `pocketCasts` is reported as unavailable.
 */
interface SessionHost {
  /**
   * Bounded HTTPS that follows no redirect and reaches public Internet addresses only, so a sign-in
   * can't be sent anywhere but Pocket Casts.
   */
  val publicHttps: HttpService

  val vault: Vault
}

/**
 * Authenticated encryption with keys that the app never sees.
 *
 * Wasmo plans a
 * [secrets vault](https://github.com/wasmcomputercompany/wasmo/blob/main/docs/platform/plans/secrets_vault.md),
 * a key-value store with authenticated encryption, but has published no interface for it. These
 * calls suspend like the rest of Wasmo's, so an adapter can later keep the value there and use its
 * key as the sealed text, without a change to the app.
 */
interface Vault {
  /** Encrypts [value] so that only [open] with the same [context] can read it. */
  suspend fun seal(context: String, value: String): String

  /** Reads what [seal] returned, or throws if it was altered or sealed for another context. */
  suspend fun open(context: String, sealed: String): String

  /** False once the host has moved to a newer key, when [sealed] should be sealed again. */
  suspend fun isCurrent(sealed: String): Boolean
}
