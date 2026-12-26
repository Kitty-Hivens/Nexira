package dev.hivens.accounts.provider.api


/**
 * Signing in to one service people have accounts with. A module brings it by an [AccountProviderContribution], and
 * whatever asks finds it by its [id] or by what it can do, never by a class.
 */
interface AuthProvider {

    /** The id stored accounts and packs' records name it by. It never changes. */
    val id: String

    /** The service's own name, the same in every language. */
    val displayName: String

    val capabilities: AuthCapabilities

    /** Where a person makes an account with this provider, or null where there is no such page. */
    val registerUrl: String? get() = null

    /**
     * What the game is told an account of this provider is, its `--userType`. `mojang` by default, which is also right for
     * a service that stands in for Mojang's.
     */
    val gameUserType: String get() = SessionData.MOJANG_USER

    /** Whether an account here is a licence of the game, which is what a pack that names no provider is played with. */
    val licensed: Boolean get() = false

    /** What a game played as an account of this provider is started with. Nothing by default, which is right for Mojang's own. */
    fun gameTerms(): GameTerms = GameTerms()

    /**
     * Authenticates against the backend.
     *
     * @throws TwoFactorRequiredException when the account has
     *         TOTP 2FA -- caller prompts for the code and calls
     *         [completeTwoFactor]. Only providers with
     *         [AuthCapabilities.supports2FA] raise this.
     * @throws AuthException for other auth errors.
     * @throws java.io.IOException on network errors.
     */
    suspend fun login(username: String, password: String): SessionData

    /**
     * Completes the 2FA flow opened by [login]. Never called on a provider
     * whose [AuthCapabilities.supports2FA] is false; such a provider may throw
     * [UnsupportedOperationException].
     *
     * [continuation] is what [TwoFactorRequiredException] answered with, carried back untouched.
     */
    suspend fun completeTwoFactor(
        username: String,
        password: String,
        continuation: String,
        code: String,
    ): SessionData
}

/** What an [AuthProvider] can do, so callers branch on capability not on `id`. */
data class AuthCapabilities(
    /** Whether the provider runs a second-factor flow, see [AuthProvider.completeTwoFactor]. */
    val supports2FA: Boolean,

    /**
     * Whether the provider uses the OAuth device-code grant (it also implements
     * [DeviceCodeAuthProvider]). The login UI shows a "sign in" device-code path
     * instead of a username/password form when this is true.
     */
    val supportsDeviceCode: Boolean = false,
)
