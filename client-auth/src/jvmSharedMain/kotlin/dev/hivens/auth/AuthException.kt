package dev.hivens.auth

import dev.hivens.auth.AuthStatus

open class AuthException(
    val status: AuthStatus,
    message: String,
    /** True when caused by an expired or invalid SSL certificate. */
    val isSslError: Boolean = false,
    /**
     * True when the failure is network-shaped (DNS, connect, reset) -- nothing
     * reached the server, so the credentials were never judged and a retry
     * once connectivity returns is safe. False for server-side rejections.
     */
    val isNetworkError: Boolean = false,
) : Exception(message)

/**
 * Thrown when the account has a second factor. Whoever caught it asks for the code and follows up
 * through the provider's `completeTwoFactor`.
 *
 * [continuation] is what that follow-up carries back, and it belongs to the provider that answered
 * it: an opaque value that means nothing here and nothing to anybody else. Null means the sign-in
 * demanded a code without saying how to continue, and the person has to start again.
 */
class TwoFactorRequiredException(
    val continuation: String?,
    val login: String,
) : AuthException(AuthStatus.NEED_2FA, "2FA required for $login")
