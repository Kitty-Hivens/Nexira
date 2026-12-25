package dev.hivens.auth

/**
 * Who a game is played as, asked once by the launch that starts it.
 *
 * The accounts answer it. Signing in again, a second factor and what is kept of either are theirs. What a game may be
 * given of the answer is the launch's.
 */
interface GameSessions {
    /**
     * The session of [provider]'s own account, whichever one the launcher shows, for a game that joins [server], or null for
     * one that joins none of the provider's.
     *
     * It takes as long as the person does: a provider that wants a code has them asked for it, with [label] as what is
     * launched. Cancelling the call takes the question away.
     */
    suspend fun open(provider: String, server: String?, label: String): SessionAnswer
}

/** What [GameSessions.open] came to. */
sealed interface SessionAnswer {
    data class Ready(val session: SessionData) : SessionAnswer

    /** Nobody is signed in with the provider, or nothing is kept to sign them in again with. */
    data object NoAccount : SessionAnswer

    /** This build signs nobody in with it. */
    data object NoProvider : SessionAnswer

    /** The provider gave no session for the account of [name]. [message] is its own. */
    data class Failed(val name: String, val cause: SignInFailure, val message: String?) : SessionAnswer

    /** The person was asked for a code and gave the launch up. */
    data object GivenUp : SessionAnswer
}

/** Why a sign-in before a game gave no session. The advice differs: a refusal is what the game's join will meet as well. */
enum class SignInFailure {
    /** The provider answered and refused: a wrong password, a locked account. */
    Rejected,

    /** Nothing reached the provider, so the account was never judged. */
    Unreachable,

    /** Anything else, which is safe to describe as neither. */
    Unknown;

    companion object {
        fun of(failure: Exception): SignInFailure = when {
            failure !is AuthException -> Unknown
            failure.isNetworkError -> Unreachable
            // The catch-all of the providers for what they could not attribute, so it is no verdict on the password.
            failure.status == AuthStatus.INTERNAL_ERROR -> Unknown
            else -> Rejected
        }
    }
}
