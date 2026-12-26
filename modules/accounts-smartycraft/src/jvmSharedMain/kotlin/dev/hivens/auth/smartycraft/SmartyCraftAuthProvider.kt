package dev.hivens.auth.smartycraft

import dev.hivens.accounts.provider.api.AuthCapabilities
import dev.hivens.accounts.provider.api.AuthException
import dev.hivens.accounts.provider.api.AuthStatus
import dev.hivens.accounts.provider.api.GameTerms
import dev.hivens.accounts.provider.api.KeptSessions
import dev.hivens.accounts.provider.api.SessionCheck
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.accounts.provider.api.TwoFactorRequiredException
import dev.hivens.http.HttpClientProvider
import dev.hivens.smartycraft.api.SmartyCraftApi
import dev.hivens.smartycraft.api.SmartyCraftStanding
import kotlinx.coroutines.CancellationException
import java.security.MessageDigest

/**
 * Signing in to SmartyCraft, through the bridge that speaks to it.
 *
 * What this used to be is worth saying, because the shape of it is the point: it built SmartyCraft's
 * twelve-field login form out of the person's own machine, hashed their password, hashed the official
 * launcher's jar to prove a version, signed each action with a ten-second time bucket, decrypted an
 * AES session with a key derived from a salt, and ran a digest chain over the result to get the token
 * the game is handed. All of that is the bridge's now. This asks two fields and reads what happened.
 *
 * The provider-agnostic session cache and the retry funnel are [AbstractCachingAuthProvider]'s. What
 * is left here is the two-factor flow, which is a flow rather than a protocol: a sign-in that needs a
 * code answers a continuation, the code call carries it back, and nothing in between is signed by us.
 */
class SmartyCraftAuthProvider internal constructor(
    private val bridge: BridgeClient,
    /** The site's sign-up page, which a person opens in a browser. Not an address of the bridge. */
    override val registerUrl: String? = null,
    /** Told the balance and the clan each sign-in answers with. */
    private val standings: SmartyCraftStandings = SmartyCraftStandings(),
    private val game: SmartyCraftGameTerms = SmartyCraftGameTerms(BridgeConfig()),
    private val kept: KeptSessions = KeptSessions { null },
) : AbstractCachingAuthProvider() {

    internal constructor(
        clientProvider: HttpClientProvider,
        config: BridgeConfig,
        registerUrl: String? = null,
        standings: SmartyCraftStandings = SmartyCraftStandings(),
        kept: KeptSessions = KeptSessions { null },
    ) : this(BridgeClient(clientProvider, config), registerUrl, standings, SmartyCraftGameTerms(config), kept)

    override val id = PROVIDER_KEY
    override val displayName = "SmartyCraft"

    override val capabilities = AuthCapabilities(supports2FA = true)

    override fun gameTerms(): GameTerms = game.terms()

    override suspend fun check(session: SessionData): SessionCheck {
        val answer = try {
            bridge.check(session.accessToken, session.uuid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.info("Whether the SmartyCraft session stands could not be asked: {}", e.javaClass.simpleName)
            return SessionCheck.CANNOT_TELL
        }
        return when (answer.stateName) {
            "stands" -> SessionCheck.STANDS
            "over" -> SessionCheck.IS_OVER.also { forgetSession(session) }
            else -> SessionCheck.CANNOT_TELL
        }
    }

    override suspend fun login(username: String, password: String): SessionData {
        val key = CacheKey(username, hashed(password))
        cachedSession(key)?.let {
            logger.info("Signing in to SmartyCraft, answered from the cache")
            return it
        }
        logger.info("Signing in to SmartyCraft")

        val answer = withRetry("auth login") { bridge.signIn(username, password) }
        return when (answer.state) {
            SignInState.SignedIn -> sessionOf(answer, password).also { cacheSession(key, it) }
            SignInState.NeedsCode -> {
                val continuation = answer.continuation
                if (continuation.isNullOrBlank()) {
                    throw AuthException(
                        AuthStatus.TWO_FACTOR_EXPIRED,
                        "The second factor cannot continue: the sign-in answered no continuation. Please log in again.",
                    )
                }
                // Not a failure: the account has a second factor, and the code call carries this back.
                throw TwoFactorRequiredException(continuation)
            }
            SignInState.Refused -> throw refusal(answer.reason)
            SignInState.Unknown -> throw AuthException(
                AuthStatus.OTHER,
                "The bridge answered a sign-in state this launcher does not know: ${answer.stateName}",
            )
        }
    }

    override suspend fun completeTwoFactor(
        username: String,
        password: String,
        continuation: String,
        code: String,
    ): SessionData {
        if (continuation.isBlank()) {
            throw AuthException(
                AuthStatus.TWO_FACTOR_EXPIRED,
                "The second factor cannot continue without the continuation the sign-in answered. Please log in again.",
            )
        }
        val answer = withRetry("twoauth verify") { bridge.confirmCode(continuation, code) }
        return when (answer.state) {
            SignInState.SignedIn -> sessionOf(answer, password)
                .copy(twoFactor = true)
                .also { cacheSession(CacheKey(username, hashed(password)), it) }
            SignInState.Refused -> throw when (answer.reason) {
                "code" -> AuthException(AuthStatus.WRONG_CODE, "Wrong code")
                else -> AuthException(
                    AuthStatus.TWO_FACTOR_EXPIRED,
                    "That sign-in is over, so it takes a new code.",
                )
            }
            // A code call that asks for a code again, or answers something new, is a flow that has
            // come apart. The documented way out of that is a fresh sign-in, and saying so beats
            // signing in again behind the person's back: that is what used to kill the session they
            // had just unlocked and ask them for code after code.
            else -> throw AuthException(
                AuthStatus.TWO_FACTOR_EXPIRED,
                "That sign-in is over, so it takes a new code.",
            )
        }
    }

    /** A session out of a signed-in answer, with no call of its own. */
    private fun sessionOf(answer: SignInAnswer, password: String): SessionData {
        val session = answer.session
            ?: throw AuthException(AuthStatus.OTHER, "The bridge answered a sign-in with no session in it")
        if (session.playerName.isBlank() || session.uuid.isBlank()) {
            throw AuthException(AuthStatus.OTHER, "Incomplete profile data")
        }
        val uuid = session.uuid.replace("-", "")
        standings.learned(uuid, SmartyCraftStanding(session.money, session.clan)) { kept.of(it) != null }
        return SessionData(
            playerName = session.playerName,
            // What a later call that acts on this account is made with, which is what this field is
            // for and why the credential store keeps it in the vault.
            uid = session.ticket,
            uuid = uuid,
            accessToken = session.token,
            cachedPassword = password,
        )
    }

    /** What a refusal means, in the launcher's own terms. */
    private fun refusal(reason: String?): AuthException = when (reason) {
        "login" -> AuthException(AuthStatus.UNKNOWN_LOGIN, "User not found")
        "password" -> AuthException(AuthStatus.WRONG_PASSWORD, "Invalid password")
        "not-activated" -> AuthException(AuthStatus.NOT_ACTIVATED, "Account is not activated. Check your email.")
        "virtual" -> AuthException(AuthStatus.OTHER, "Virtual account")
        else -> AuthException(AuthStatus.OTHER, "Sign-in refused: ${reason ?: "no reason given"}")
    }

    /**
     * The session cache's key carries a hash of the password rather than the password, so a second
     * attempt with the wrong one cannot be answered out of the cache. It never leaves this process:
     * what the bridge is sent is the password itself, over TLS, and nothing derived from it.
     */
    private fun hashed(password: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(password.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    companion object {
        const val PROVIDER_KEY: String = SmartyCraftApi.PROVIDER
    }
}
