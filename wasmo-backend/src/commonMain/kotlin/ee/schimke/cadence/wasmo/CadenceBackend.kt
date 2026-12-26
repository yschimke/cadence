package ee.schimke.cadence.wasmo

import wasmo.sql.get
import wit.wasmo.http.v0_1_0.HttpRequest
import wit.wasmo.http.v0_1_0.HttpResponse
import wit.wasmo.http.v0_1_0.HttpService
import wit.wasmo.jobs.v0_1_0.JobHandler
import wit.wasmo.jobs.v0_1_0.JobHandlerFactory
import wit.wasmo.platform.v0_1_0.Wasmo

/**
 * Cadence's server side on Wasmo: settings and the podcast library shared by the owner's browsers
 * and, where the host supplies a [SessionHost], a Pocket Casts sign-in for all of them.
 */
class CadenceBackend(private val host: Wasmo.Host, private val sessionHost: SessionHost? = null) :
  Wasmo.Guest {
  // Wasmo's JVM loader creates an app for every call and never closes it, so each call opens and
  // closes its own database handle.
  override val httpService =
    object : HttpService {
      override suspend fun execute(request: HttpRequest): HttpResponse =
        host.sqlDatabaseFactory.get().use {
          val db = CadenceDb(it)
          CadenceHttpService(db, pocketCasts(db)).execute(request)
        }
    }

  override val jobHandlerFactory =
    object : JobHandlerFactory {
      override fun get(name: String): JobHandler = error("unexpected job queue: $name")
    }

  override suspend fun afterInstall(oldVersion: Long, newVersion: Long) {
    host.sqlDatabaseFactory.get().use { CadenceDb(it).ensureSchema() }
  }

  /**
   * For a host that can remove apps to call first. Settings are kept for a reinstall, but the
   * Pocket Casts sign-in is forgotten.
   */
  suspend fun beforeRemove() {
    host.sqlDatabaseFactory.get().use {
      val db = CadenceDb(it)
      db.ensureSchema()
      pocketCasts(db)?.forgetForRemoval()
    }
  }

  private fun pocketCasts(db: CadenceDb): PocketCastsService? = sessionHost?.let {
    PocketCastsService(db, it.vault, it.publicHttps, host.systemClock)
  }
}
