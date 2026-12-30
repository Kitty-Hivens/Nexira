package dev.hivens.accounts.sessions.api

import dev.hivens.accounts.provider.api.GameTerms
import dev.hivens.accounts.provider.api.SessionData

/**
 * Who a game is played as, asked once by the launch that starts it.
 *
 * The accounts answer it. Signing in again, a second factor and what is kept of either are theirs. What a game may be
 * given of the answer is the launch's.
 */
interface GameSessions {
    /**
     * The session of [provider]'s own account, whichever one the launcher shows, or of an account that is a licence of the
     * game where [provider] is null.
     *
     * It takes as long as the person does: a provider that wants a code has them asked for it, with [label] as what is
     * launched. Cancelling the call takes the question away.
     */
    suspend fun open(provider: String?, label: String): SessionAnswer

    /**
     * The account [open] would sign in, as it is kept, with nobody asked and nothing renewed, and what its provider wants
     * the game started with. A game may be played offline by this alone: [SessionAnswer.Ready] says that the provider
     * confirmed a sign-in before, since the account holds a token of it, run out or not. One that holds none is no account.
     */
    suspend fun known(provider: String?): SessionAnswer
}

/** What [GameSessions.open] came to. */
sealed interface SessionAnswer {
    /** [session], and the [terms] its provider wants the game started with. */
    data class Ready(val session: SessionData, val terms: GameTerms = GameTerms()) : SessionAnswer

    /**
     * Nobody is signed in with [provider], or nothing is kept to sign them in again with. [name] is what the provider
     * calls itself, and [licence] whether an account there is a licence of the game, for whoever tells the person.
     * [signedInBefore] is the second case: the account is here and [GameSessions.known] answers with it.
     */
    data class NoAccount(
        val provider: String,
        val name: String = provider,
        val licence: Boolean = false,
        val signedInBefore: Boolean = false,
    ) : SessionAnswer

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
    Unknown,
}
