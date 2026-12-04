package com.pixgo.app.core.gallery

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import net.openid.appauth.AuthState
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.CodeVerifierUtil
import net.openid.appauth.ResponseTypeValues
import org.json.JSONObject

class GalleryAuthException(message: String, cause: Throwable? = null) : Exception(message, cause)

data class GalleryIdentityProfile(
    val subject: String,
    val displayName: String,
    val email: String
)

@Singleton
class GalleryTokenProvider @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: GallerySyncSettingsRepository
) {
    suspend fun freshAccessToken(): String = withContext(Dispatchers.IO) {
        val authState = settings.loadAuthState() ?: throw GalleryAuthException("Gallery account is not connected")
        val service = AuthorizationService(context)
        try {
            val token = suspendCancellableCoroutine<String> { continuation ->
                authState.performActionWithFreshTokens(service) { accessToken, _, exception ->
                    if (!continuation.isActive) return@performActionWithFreshTokens
                    if (exception != null || accessToken.isNullOrBlank()) {
                        continuation.resumeWithException(GalleryAuthException("Gallery login expired; reconnect the account", exception))
                    } else {
                        continuation.resume(accessToken)
                    }
                }
            }
            settings.saveAuthState(authState)
            token
        } finally {
            service.dispose()
        }
    }
}

@Singleton
class GalleryOidcManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: GallerySyncSettingsRepository,
    private val tokenProvider: GalleryTokenProvider
) {
    suspend fun createAuthorizationIntent(): Intent {
        val clientId = com.pixgo.app.BuildConfig.GALLERY_OIDC_CLIENT_ID.trim()
        val redirect = com.pixgo.app.BuildConfig.GALLERY_OIDC_REDIRECT_URI.trim()
        if (clientId.isBlank()) throw GalleryAuthException("Identity public client_id has not been configured")
        if (redirect.isBlank()) throw GalleryAuthException("Identity redirect URI has not been configured")
        val redirectUri = redirect.toUri()
        if (redirectUri.scheme != context.packageName || redirectUri.host != null ||
            redirectUri.path != "/oauth2redirect" || redirectUri.query != null || redirectUri.fragment != null
        ) throw GalleryAuthException("OIDC redirect URI is not the registered PixGo callback")
        val configuration = discoverConfiguration()
        val request = AuthorizationRequest.Builder(
            configuration,
            clientId,
            ResponseTypeValues.CODE,
            redirectUri
        )
            .setScope("openid email profile")
            .setCodeVerifier(CodeVerifierUtil.generateRandomCodeVerifier())
            .build()
        val service = AuthorizationService(context)
        return try {
            service.getAuthorizationRequestIntent(request)
        } finally {
            service.dispose()
        }
    }

    suspend fun completeAuthorization(resultIntent: Intent?): GalleryIdentityProfile {
        val result = resultIntent ?: throw GalleryAuthException("Identity authorization response is missing")
        val error = AuthorizationException.fromIntent(result)
        if (error != null) throw GalleryAuthException("Identity authorization was not completed", error)
        val response = AuthorizationResponse.fromIntent(result)
            ?: throw GalleryAuthException("Identity authorization response is missing")
        val request = response.request
        if (response.state.isNullOrBlank() || response.state != request.state) {
            throw GalleryAuthException("OIDC state validation failed")
        }
        if (request.codeVerifier.isNullOrBlank() || request.codeVerifierChallengeMethod != AuthorizationRequest.CODE_CHALLENGE_METHOD_S256) {
            throw GalleryAuthException("OIDC S256 PKCE validation failed")
        }
        val state = AuthState(response, null)
        val service = AuthorizationService(context)
        try {
            suspendCancellableCoroutine<Unit> { continuation ->
                service.performTokenRequest(response.createTokenExchangeRequest()) { tokenResponse, tokenError ->
                    state.update(tokenResponse, tokenError)
                    if (!continuation.isActive) return@performTokenRequest
                    if (tokenError != null || tokenResponse?.accessToken.isNullOrBlank()) {
                        continuation.resumeWithException(GalleryAuthException("Identity code exchange failed", tokenError))
                    } else {
                        continuation.resume(Unit)
                    }
                }
            }
            settings.saveAuthState(state)
            settings.clearRegisteredDeviceId()
        } finally {
            service.dispose()
        }
        val accessToken = tokenProvider.freshAccessToken()
        val userInfoEndpoint = request.configuration.discoveryDoc?.docJson?.optString("userinfo_endpoint")
            ?.takeIf(String::isNotBlank)
            ?: throw GalleryAuthException("Identity UserInfo endpoint is unavailable")
        return fetchUserInfo(userInfoEndpoint, accessToken)
    }

    suspend fun restoreProfile(): GalleryIdentityProfile {
        val accessToken = tokenProvider.freshAccessToken()
        val config = discoverConfiguration()
        val endpoint = config.discoveryDoc?.docJson?.optString("userinfo_endpoint")
            ?.takeIf(String::isNotBlank)
            ?: throw GalleryAuthException("Identity UserInfo endpoint is unavailable")
        return fetchUserInfo(endpoint, accessToken)
    }

    suspend fun logout() {
        settings.clearSession()
    }

    private suspend fun discoverConfiguration(): AuthorizationServiceConfiguration =
        suspendCancellableCoroutine { continuation ->
            AuthorizationServiceConfiguration.fetchFromIssuer(ISSUER.toUri()) { configuration, exception ->
                if (!continuation.isActive) return@fetchFromIssuer
                if (exception != null || configuration == null) {
                    continuation.resumeWithException(GalleryAuthException("Unable to load Identity OpenID configuration", exception))
                    return@fetchFromIssuer
                }
                val discovery = configuration.discoveryDoc
                val discoveredIssuer = discovery?.issuer
                val userInfoEndpoint = discovery?.docJson?.optString("userinfo_endpoint").orEmpty()
                if (discoveredIssuer != ISSUER || !isHttps(configuration.authorizationEndpoint.toString()) ||
                    !isHttps(configuration.tokenEndpoint.toString()) || !isHttps(userInfoEndpoint)
                ) {
                    continuation.resumeWithException(GalleryAuthException("Identity configuration issuer or endpoint validation failed"))
                } else {
                    continuation.resume(configuration)
                }
            }
        }

    private suspend fun fetchUserInfo(endpoint: String, accessToken: String): GalleryIdentityProfile = withContext(Dispatchers.IO) {
        if (!isHttps(endpoint)) throw GalleryAuthException("Identity UserInfo endpoint must use HTTPS")
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 15_000
            connection.readTimeout = 15_000
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Authorization", "Bearer $accessToken")
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) throw GalleryAuthException("Identity UserInfo request failed (${connection.responseCode})")
            val body = connection.inputStream.use { input ->
                val bytes = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (bytes.size() < MAX_USERINFO_BYTES) {
                    val count = input.read(buffer, 0, minOf(buffer.size, MAX_USERINFO_BYTES - bytes.size()))
                    if (count < 0) break
                    bytes.write(buffer, 0, count)
                }
                bytes.toString(Charsets.UTF_8.name())
            }
            val root = JSONObject(body)
            val json = root.optJSONObject("data") ?: root.optJSONObject("user") ?: root
            val subject = json.optString("sub").ifBlank { json.optString("id") }
            if (subject.isBlank()) throw GalleryAuthException("Identity UserInfo response has no subject")
            val profile = GalleryIdentityProfile(
                subject = subject,
                displayName = json.optString("name").ifBlank { json.optString("preferred_username") },
                email = json.optString("email")
            )
            val subjectHash = settings.saveCurrentAccountSubject(profile.subject)
            settings.clearSelectedTargetIfAccountChanged(subjectHash)
            profile
        } finally {
            connection.disconnect()
        }
    }

    private fun isHttps(value: String): Boolean = runCatching { value.toUri().scheme == "https" }.getOrDefault(false)

    companion object {
        private const val MAX_USERINFO_BYTES = 64 * 1024
        const val ISSUER = "https://auth.guliacer.dpdns.org"
    }
}
