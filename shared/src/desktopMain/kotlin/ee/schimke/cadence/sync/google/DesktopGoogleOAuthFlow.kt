package ee.schimke.cadence.sync.google

import com.sun.net.httpserver.HttpServer
import ee.schimke.cadence.net.SharedHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.forms.submitForm
import io.ktor.client.statement.bodyAsText
import io.ktor.http.parameters
import java.awt.Desktop
import java.net.InetSocketAddress
import java.net.URI
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Desktop installed-app OAuth 2.0 flow with PKCE. Pops the browser at Google's consent screen,
 * catches the redirect on a short-lived loopback server, and exchanges the code for tokens.
 *
 * Fails with [IllegalStateException] when a desktop browser cannot be launched (headless session),
 * so the UI can offer "copy the URL manually" as a follow-up.
 */
class DesktopGoogleOAuthFlow(
  private val config: OAuthConfig,
  private val http: HttpClient = SharedHttpClient.client,
  private val timeout: Duration = 5.minutes,
) : GoogleOAuthFlow {
  private val json = Json { ignoreUnknownKeys = true }

  override suspend fun authorize(): GoogleAccount =
    withContext(Dispatchers.IO) {
      val pkce = generatePkce()
      val state = generateState()
      val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
      try {
        val port = server.address.port
        val redirectUri = "http://127.0.0.1:$port/callback"
        // Start the server before opening the browser; otherwise Google's redirect races the
        // local listener and lands on connection refused.
        val awaitCode = installCallbackHandler(server, redirectUri, state)
        server.start()
        openBrowser(authorizationUrl(redirectUri, pkce.challenge, state))
        val code = withTimeout(timeout) { awaitCode() }
        val tokens = exchangeCode(code, redirectUri, pkce.verifier)
        val email = fetchGoogleUserEmail(tokens.accessToken)
        GoogleAccount(
          email = email,
          refreshToken = tokens.refreshToken,
          accessToken = tokens.accessToken,
          accessTokenExpiresAtMillis = System.currentTimeMillis() + tokens.expiresIn * 1000L,
        )
      } finally {
        server.stop(0)
      }
    }

  override suspend fun refresh(account: GoogleAccount): GoogleAccount =
    refreshGoogleAccessToken(config, account)

  private fun generateState(): String {
    val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
  }

  private fun authorizationUrl(redirectUri: String, challenge: String, state: String): String {
    val params =
      mapOf(
        "client_id" to config.clientId,
        "redirect_uri" to redirectUri,
        "response_type" to "code",
        "scope" to "$GOOGLE_DRIVE_APPDATA_SCOPE $GOOGLE_OPENID_EMAIL_SCOPE",
        "code_challenge" to challenge,
        "code_challenge_method" to "S256",
        "state" to state,
        "access_type" to "offline",
        "prompt" to "consent",
      )
    val query = params.entries.joinToString("&") { (k, v) -> "$k=${encode(v)}" }
    return "https://accounts.google.com/o/oauth2/v2/auth?$query"
  }

  /**
   * Installs the callback handler on [server] and returns a suspend lambda that resumes with the
   * ?code=... value once the browser redirects. The caller starts the server before opening the
   * browser so Google's redirect never races the listener.
   */
  private fun installCallbackHandler(
    server: HttpServer,
    redirectUri: String,
    expectedState: String,
  ): suspend () -> String {
    val path = URI.create(redirectUri).path
    val slot = java.util.concurrent.CompletableFuture<String>()
    val expectedStateBytes = expectedState.toByteArray(StandardCharsets.UTF_8)
    server.createContext(path) { exchange ->
      val query = exchange.requestURI.query.orEmpty()
      val params =
        query
          .split('&')
          .mapNotNull {
            val eq = it.indexOf('=')
            if (eq < 0) null else decode(it.substring(0, eq)) to decode(it.substring(eq + 1))
          }
          .toMap()
      val receivedState = params["state"]?.toByteArray(StandardCharsets.UTF_8)
      val stateValid =
        receivedState != null && MessageDigest.isEqual(expectedStateBytes, receivedState)
      if (!stateValid) {
        val bytes = "Sign-in rejected: invalid state.".toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.add("Content-Type", "text/plain; charset=utf-8")
        exchange.sendResponseHeaders(400, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
        return@createContext
      }
      val code = params["code"]
      val error = params["error"]
      val body =
        if (code != null) "You can close this window." else "Sign-in failed: ${error ?: "no code"}"
      val bytes = body.toByteArray(StandardCharsets.UTF_8)
      exchange.responseHeaders.add("Content-Type", "text/plain; charset=utf-8")
      exchange.sendResponseHeaders(200, bytes.size.toLong())
      exchange.responseBody.use { it.write(bytes) }
      if (code != null) slot.complete(code)
      else
        slot.completeExceptionally(
          IllegalStateException("Google sign-in failed: ${error ?: "no code"}"),
        )
    }
    return {
      suspendCancellableCoroutine { continuation ->
        slot.whenComplete { value, err ->
          if (err != null) continuation.resumeWithException(err) else continuation.resume(value)
        }
        continuation.invokeOnCancellation { slot.cancel(true) }
      }
    }
  }

  private suspend fun exchangeCode(
    code: String,
    redirectUri: String,
    verifier: String,
  ): TokenResponse {
    val response =
      http.submitForm(
        url = "https://oauth2.googleapis.com/token",
        formParameters =
          parameters {
            append("code", code)
            append("client_id", config.clientId)
            append("client_secret", config.clientSecret)
            append("redirect_uri", redirectUri)
            append("grant_type", "authorization_code")
            append("code_verifier", verifier)
          },
      )
    val status = response.status.value
    val text = response.bodyAsText()
    check(status == 200) { "Token exchange failed ($status): $text" }
    return json.decodeFromString(text)
  }

  private fun openBrowser(url: String) {
    if (!Desktop.isDesktopSupported() || !Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
      throw IllegalStateException(
        "No desktop browser available. Open this URL manually to continue:\n$url",
      )
    }
    Desktop.getDesktop().browse(URI(url))
  }

  private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

  private fun decode(value: String): String =
    java.net.URLDecoder.decode(value, StandardCharsets.UTF_8)

  @Serializable
  private data class TokenResponse(
    val access_token: String,
    val refresh_token: String? = null,
    val expires_in: Int,
    val scope: String? = null,
    val token_type: String? = null,
  ) {
    val accessToken
      get() = access_token

    val refreshToken
      get() = refresh_token ?: ""

    val expiresIn
      get() = expires_in
  }
}
