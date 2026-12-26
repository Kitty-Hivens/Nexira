package dev.hivens.accounts

import dev.hivens.accounts.api.SignInError
import dev.hivens.accounts.provider.api.AuthException
import dev.hivens.accounts.provider.api.AuthStatus
import dev.hivens.accounts.sessions.api.SignInFailure

/** [failure] of a sign-in as a widget reads it: a code for what a person can act on, and the provider's words beside it. */
internal fun signInErrorOf(failure: Exception): SignInError {
    val said = failure.message?.replace("java.lang.Exception: ", "")?.substringAfter("API: ")
    val code = when {
        failure !is AuthException -> SignInError.FAILED
        failure.isNetworkError -> SignInError.UNREACHABLE
        else -> when (failure.status) {
            AuthStatus.UNKNOWN_LOGIN -> SignInError.UNKNOWN_LOGIN
            AuthStatus.WRONG_PASSWORD -> SignInError.WRONG_PASSWORD
            AuthStatus.NOT_ACTIVATED -> SignInError.NOT_ACTIVATED
            AuthStatus.WRONG_CODE -> SignInError.WRONG_CODE
            AuthStatus.TWO_FACTOR_EXPIRED -> SignInError.SECOND_FACTOR_EXPIRED
            AuthStatus.DECLINED -> SignInError.DECLINED
            AuthStatus.DEVICE_CODE_EXPIRED -> SignInError.DEVICE_CODE_EXPIRED
            AuthStatus.NO_GAME -> SignInError.NO_GAME
            AuthStatus.NO_PROFILE -> SignInError.NO_PROFILE
            AuthStatus.REGION -> SignInError.REGION
            AuthStatus.CHILD_ACCOUNT -> SignInError.CHILD_ACCOUNT
            AuthStatus.SECOND_FACTOR, AuthStatus.OTHER, AuthStatus.RENEWAL_REFUSED -> SignInError.REJECTED
        }
    }
    return SignInError(code, said, (failure as? AuthException)?.page)
}

/** Why [failure] gave a game no session, as the launch is told it. */
internal fun signInFailureOf(failure: Exception): SignInFailure = when {
    failure !is AuthException -> SignInFailure.Unknown
    failure.isNetworkError -> SignInFailure.Unreachable
    // The catch-all of the providers for what they could not attribute, so it is no verdict on the password.
    failure.status == AuthStatus.OTHER -> SignInFailure.Unknown
    else -> SignInFailure.Rejected
}

/**
 * [failure] of a sign-in as a log line carries it. A provider's refusal is written with its words, and of anything else
 * only the kind is, since the message of a failure nobody foresaw may quote an answer with a token in it.
 */
internal fun signInLineOf(failure: Exception): String = when {
    failure !is AuthException -> failure.javaClass.simpleName
    failure.isNetworkError -> "not reached (${failure.message})"
    else -> "${failure.status} (${failure.message})"
}
