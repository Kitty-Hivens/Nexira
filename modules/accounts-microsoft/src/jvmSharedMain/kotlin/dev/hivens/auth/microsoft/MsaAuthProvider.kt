package dev.hivens.auth.microsoft

import dev.hivens.accounts.provider.api.AuthCapabilities
import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.accounts.provider.api.DeviceCodeAuthProvider
import dev.hivens.accounts.provider.api.DeviceCodeChallenge
import dev.hivens.accounts.provider.api.RefreshableAuthProvider
import dev.hivens.accounts.provider.api.AuthException
import dev.hivens.http.HttpClientProvider
import dev.hivens.accounts.provider.api.AuthStatus
import dev.hivens.accounts.provider.api.SessionData
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.delay
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.URLEncoder
import java.util.Base64
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Microsoft (MSA) auth via the OAuth 2.0 device-code grant, then the Xbox Live
 * -> XSTS -> Minecraft-services token exchange + profile fetch.
 *
 * login.microsoftonline.com, *.xboxlive.com and api.minecraftservices.com must be
 * reached under strict TLS, whatever [HttpClientProvider] is handed. Implements [AuthProvider] so the
 * registry/gate see it as a provider, and [DeviceCodeAuthProvider] as the
 * interactive entry point; [login] and [completeTwoFactor] are unsupported --
 * there is no username/password path.
 *
 * Responses are read as text and decoded explicitly (no reliance on the injected
 * client having ContentNegotiation installed); request bodies are sent raw
 * (form-encoded or JSON string), so the provider is engine-agnostic.
 *
 * What goes wrong comes out as an [AuthException] that quotes no answer: nearly every answer here
 * carries a token, and a message ends in a log and on the screen.
 */
class MsaAuthProvider(
    private val httpProvider: HttpClientProvider,
    private val clientId: String,
    private val json: Json = DEFAULT_JSON,
) : AuthProvider, DeviceCodeAuthProvider, RefreshableAuthProvider {

    private val http get() = httpProvider.current

    override val id: String = PROVIDER_KEY
    override val displayName: String = "Microsoft"
    override val capabilities = AuthCapabilities(supports2FA = false, supportsDeviceCode = true)
    override val gameUserType: String = "msa"
    override val licensed: Boolean = true

    override suspend fun login(username: String, password: String): SessionData =
        throw UnsupportedOperationException("Microsoft uses the device-code flow, not username/password")

    override suspend fun requestDeviceCode(): DeviceCodeChallenge = reaching {
        val resp = http.post(DEVICE_CODE_URL) {
            contentType(ContentType.Application.FormUrlEncoded)
            setBody(form("client_id" to clientId, "scope" to SCOPE))
        }
        val text = resp.bodyAsText()
        if (!resp.status.isSuccess()) throw err("device-code request failed: ${resp.refusal(text)}")
        val dc = read(DeviceCodeResponse.serializer(), text, "the device-code request")
        DeviceCodeChallenge(
            userCode = dc.userCode,
            verificationUri = dc.verificationUri,
            deviceCode = dc.deviceCode,
            intervalSeconds = dc.interval,
            expiresInSeconds = dc.expiresIn,
        )
    }

    override suspend fun awaitToken(challenge: DeviceCodeChallenge): SessionData = reaching { poll(challenge) }

    /**
     * Asks until the code is answered or has run out. A poll that reaches nobody is asked again: the person is on Microsoft's
     * page meanwhile, and a phone takes the network from what is not on the screen.
     */
    private suspend fun poll(challenge: DeviceCodeChallenge): SessionData {
        var intervalMs = challenge.intervalSeconds.coerceAtLeast(1) * 1000L
        var waitedMs = 0L
        val maxMs = challenge.expiresInSeconds.coerceAtLeast(1) * 1000L
        while (waitedMs < maxMs) {
            delay(intervalMs.milliseconds)            // also the cancellation point: dialog dismiss aborts here
            waitedMs += intervalMs
            val (resp, text) = try {
                val answer = http.post(TOKEN_URL) {
                    contentType(ContentType.Application.FormUrlEncoded)
                    setBody(form(
                        "grant_type" to DEVICE_CODE_GRANT,
                        "client_id" to clientId,
                        "device_code" to challenge.deviceCode,
                    ))
                }
                answer to answer.bodyAsText()
            } catch (_: IOException) {
                continue
            }
            if (resp.status.isSuccess()) {
                return exchangeOnce(read(TokenResponse.serializer(), text, "the token poll"))
            }
            if (resp.status.value >= 500) continue
            when (errorIn(text)) {
                "authorization_pending" -> continue
                "slow_down" -> intervalMs += 5_000L
                "authorization_declined" -> throw err("sign-in was declined", AuthStatus.DECLINED)
                "expired_token" -> throw codeExpired()
                else -> throw err("token poll failed: ${resp.refusal(text)}")
            }
        }
        throw codeExpired()
    }

    /** [exchangeToSession] for a code that is spent: it is answered once, so a network that is away for a moment is waited for. */
    private suspend fun exchangeOnce(token: TokenResponse): SessionData {
        repeat(EXCHANGE_TRIES - 1) {
            try {
                return exchangeToSession(token)
            } catch (_: IOException) {
                delay(EXCHANGE_AGAIN)
            }
        }
        return exchangeToSession(token)
    }

    private fun codeExpired() = err("the device code expired -- start again", AuthStatus.DEVICE_CODE_EXPIRED)

    /** Silent re-auth from a stored refresh token; re-runs the Xbox/Minecraft exchange. */
    override suspend fun refresh(refreshToken: String, rotated: (String) -> Unit): SessionData = reaching {
        val resp = http.post(TOKEN_URL) {
            contentType(ContentType.Application.FormUrlEncoded)
            setBody(form(
                "grant_type" to "refresh_token",
                "client_id" to clientId,
                "refresh_token" to refreshToken,
                "scope" to SCOPE,
            ))
        }
        val text = resp.bodyAsText()
        if (!resp.status.isSuccess()) {
            val status = if (errorIn(text) in ASKS_FOR_THE_PERSON) AuthStatus.RENEWAL_REFUSED else AuthStatus.OTHER
            throw err("token refresh failed: ${resp.refusal(text)}", status)
        }
        val token = read(TokenResponse.serializer(), text, "the token refresh")
        if (token.refreshToken.isNotBlank()) rotated(token.refreshToken)
        exchangeToSession(token)
    }

    /** The access token of the Minecraft services is a JWT, and its `exp` says until when it is taken. */
    override fun expiresAt(session: SessionData): Long? = runCatching {
        val claims = Base64.getUrlDecoder().decode(session.accessToken.split('.')[1]).decodeToString()
        json.decodeFromString(TokenClaims.serializer(), claims).exp?.let { it * 1000L }
    }.getOrNull()

    private suspend fun exchangeToSession(token: TokenResponse): SessionData {
        val (xblToken, uhs) = xblAuthenticate(token.accessToken)
        val xstsToken = xstsAuthorize(xblToken)
        val mcToken = minecraftLogin(uhs, xstsToken)
        val profile = minecraftProfile(mcToken)
        return SessionData(
            playerName = profile.name,
            uuid = profile.id.replace("-", ""),
            accessToken = mcToken,
            refreshToken = token.refreshToken.ifBlank { null },
            offline = false,
        )
    }

    private suspend fun xblAuthenticate(msaAccessToken: String): Pair<String, String> {
        val resp = http.post(XBL_AUTH_URL) {
            jsonBody(
                """{"Properties":{"AuthMethod":"RPS","SiteName":"user.auth.xboxlive.com",""" +
                    """"RpsTicket":"d=$msaAccessToken"},"RelyingParty":"http://auth.xboxlive.com","TokenType":"JWT"}""",
            )
        }
        val text = resp.bodyAsText()
        if (!resp.status.isSuccess()) throw err("Xbox Live authentication failed: ${resp.refusal(text)}")
        val xbl = read(XblResponse.serializer(), text, "Xbox Live")
        val uhs = xbl.displayClaims.xui.firstOrNull()?.uhs
            ?: throw err("Xbox Live returned no user hash")
        return xbl.token to uhs
    }

    private suspend fun xstsAuthorize(xblToken: String): String {
        val resp = http.post(XSTS_AUTH_URL) {
            jsonBody(
                """{"Properties":{"SandboxId":"RETAIL","UserTokens":["$xblToken"]},""" +
                    """"RelyingParty":"rp://api.minecraftservices.com/","TokenType":"JWT"}""",
            )
        }
        val text = resp.bodyAsText()
        if (resp.status.value == 401) {
            val xErr = runCatching { json.decodeFromString(XstsErrorResponse.serializer(), text).xErr }.getOrNull()
            throw when (xErr) {
                2148916233L -> err("this account has no Xbox profile", AuthStatus.NO_PROFILE, page = XBOX_PAGE)
                2148916235L -> err("Xbox Live is not available in this account's region", AuthStatus.REGION)
                2148916238L -> err("this is a child account; add it to a Family group to play", AuthStatus.CHILD_ACCOUNT)
                else -> err("Xbox XSTS authorization failed (XErr=$xErr)")
            }
        }
        if (!resp.status.isSuccess()) throw err("Xbox XSTS authorization failed: ${resp.refusal(text)}")
        return read(XstsResponse.serializer(), text, "Xbox XSTS").token
    }

    private suspend fun minecraftLogin(uhs: String, xstsToken: String): String {
        val resp = http.post(MC_LOGIN_URL) {
            jsonBody("""{"identityToken":"XBL3.0 x=$uhs;$xstsToken"}""")
        }
        val text = resp.bodyAsText()
        if (!resp.status.isSuccess()) throw err("Minecraft services login failed: ${resp.refusal(text)}")
        return read(McLoginResponse.serializer(), text, "the Minecraft services login").accessToken
    }

    private suspend fun minecraftProfile(mcToken: String): McProfileResponse {
        val resp = http.get(MC_PROFILE_URL) { headers.append("Authorization", "Bearer $mcToken") }
        if (resp.status.value == 404) throw err("this Microsoft account does not own Minecraft: Java Edition", AuthStatus.NO_GAME)
        val text = resp.bodyAsText()
        if (!resp.status.isSuccess()) throw err("Minecraft profile fetch failed: ${resp.refusal(text)}")
        return read(McProfileResponse.serializer(), text, "the Minecraft profile")
    }

    private fun HttpRequestBuilder.jsonBody(body: String) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    private fun form(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (k, v) -> "${enc(k)}=${enc(v)}" }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun err(message: String, status: AuthStatus = AuthStatus.OTHER, page: String? = null): AuthException =
        AuthException(status, "Microsoft sign-in: $message", page = page)

    /** Runs [block], with what never got an answer told apart from what was answered. */
    private suspend fun <T> reaching(block: suspend () -> T): T = try {
        block()
    } catch (e: IOException) {
        throw AuthException(AuthStatus.OTHER, "Microsoft sign-in: not reached (${e.message})", isNetworkError = true).initCause(e)
    }

    /** [text] as [serializer] reads it. The decoder's own failure is dropped, since it quotes what it could not read. */
    private fun <T> read(serializer: KSerializer<T>, text: String, whose: String): T = try {
        json.decodeFromString(serializer, text)
    } catch (_: SerializationException) {
        throw err("the answer of $whose has a shape this launcher cannot read")
    }

    private fun errorIn(text: String): String? = runCatching { json.decodeFromString(Refusal.serializer(), text) }.getOrNull()?.error

    /** What a refused call says of itself: its status and the two fields that name a reason, and no more of [text]. */
    private fun HttpResponse.refusal(text: String): String {
        val said = runCatching { json.decodeFromString(Refusal.serializer(), text) }.getOrNull()
        return listOfNotNull(status.value.toString(), said?.error, said?.errorMessage).joinToString(" ")
    }

    @Serializable
    private data class DeviceCodeResponse(
        @SerialName("device_code") val deviceCode: String,
        @SerialName("user_code") val userCode: String,
        @SerialName("verification_uri") val verificationUri: String,
        @SerialName("expires_in") val expiresIn: Int,
        val interval: Int = 5,
    )

    @Serializable
    private data class TokenResponse(
        @SerialName("access_token") val accessToken: String,
        @SerialName("refresh_token") val refreshToken: String = "",
        @SerialName("expires_in") val expiresIn: Int = 0,
    )

    @Serializable
    private data class Refusal(val error: String? = null, val errorMessage: String? = null)

    @Serializable
    private data class TokenClaims(val exp: Long? = null)

    @Serializable
    private data class XblResponse(
        @SerialName("Token") val token: String,
        @SerialName("DisplayClaims") val displayClaims: DisplayClaims = DisplayClaims(),
    )

    @Serializable
    private data class DisplayClaims(val xui: List<Xui> = emptyList())

    @Serializable
    private data class Xui(val uhs: String = "")

    @Serializable
    private data class XstsResponse(@SerialName("Token") val token: String)

    @Serializable
    private data class XstsErrorResponse(@SerialName("XErr") val xErr: Long = 0)

    @Serializable
    private data class McLoginResponse(@SerialName("access_token") val accessToken: String)

    @Serializable
    private data class McProfileResponse(val id: String, val name: String)

    companion object {
        const val PROVIDER_KEY = "microsoft"

        private const val DEVICE_CODE_GRANT = "urn:ietf:params:oauth:grant-type:device_code"
        private const val SCOPE = "XboxLive.signin offline_access"

        /** How often the exchange after an answered code is tried, and how long apart: five minutes in all. */
        private const val EXCHANGE_TRIES = 100
        private val EXCHANGE_AGAIN = 3.seconds

        /** The refusals of a refresh that only a sign-in by the person answers. */
        private val ASKS_FOR_THE_PERSON = setOf("invalid_grant", "interaction_required", "login_required", "consent_required")

        // The "consumers" authority is the personal-Microsoft-account tenant for
        // Minecraft/Xbox sign-in; the rest are Microsoft's fixed service endpoints.
        private const val DEVICE_CODE_URL = "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"
        private const val TOKEN_URL       = "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
        private const val XBL_AUTH_URL    = "https://user.auth.xboxlive.com/user/authenticate"
        private const val XSTS_AUTH_URL   = "https://xsts.auth.xboxlive.com/xsts/authorize"
        private const val MC_LOGIN_URL    = "https://api.minecraftservices.com/authentication/login_with_xbox"
        private const val MC_PROFILE_URL  = "https://api.minecraftservices.com/minecraft/profile"

        /** Where a person makes the Xbox profile their account lacks. */
        private const val XBOX_PAGE       = "https://www.xbox.com"

        private val DEFAULT_JSON = Json { ignoreUnknownKeys = true }
    }
}
