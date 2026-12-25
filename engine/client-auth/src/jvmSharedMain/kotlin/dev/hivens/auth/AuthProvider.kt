package dev.hivens.auth

import dev.hivens.auth.SessionData

/**
 * A pluggable authentication backend. The launcher binds exactly one as the
 * active provider (today SmartyCraft; a Mojang / first-party provider is the
 * long arc). Provider-agnostic code -- the login panel, auto-login, the
 * session cache base -- talks to this interface and never to a concrete
 * backend.
 *
 * The contract mirrors the old `IAuthService` so consumers move by import
 * alone, with [capabilities] added so the UI can branch on what a provider
 * actually supports (e.g. skip the 2FA prompt path entirely).
 */
interface AuthProvider {

    /** Stable identifier, e.g. `"smartycraft"`. */
    val id: String

    /** Human-facing label for a future provider picker. */
    val displayName: String

    val capabilities: AuthCapabilities

    /**
     * The server a sign-in that names none signs in for: a sign-in by hand, and one
     * made from a stored account at startup. Empty for a provider with no such notion.
     */
    val defaultServerId: String get() = ""

    /** Where a person makes an account with this provider, or null where there is no such page. */
    val registerUrl: String? get() = null

    /**
     * What the game is told an account of this provider is, its `--userType`. `mojang` by default, which is also right for
     * a service that stands in for Mojang's.
     */
    val gameUserType: String get() = SessionData.MOJANG_USER

    /**
     * Authenticates against the backend.
     *
     * @throws dev.hivens.auth.TwoFactorRequiredException when the account has
     *         TOTP 2FA -- caller prompts for the code and calls
     *         [completeTwoFactor]. Only providers with
     *         [AuthCapabilities.supports2FA] raise this.
     * @throws dev.hivens.auth.AuthException for other auth errors.
     * @throws java.io.IOException on network errors.
     */
    suspend fun login(username: String, password: String, serverId: String): SessionData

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
        serverId: String,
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
