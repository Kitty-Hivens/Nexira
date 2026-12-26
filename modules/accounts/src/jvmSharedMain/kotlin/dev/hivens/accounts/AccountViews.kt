package dev.hivens.accounts

import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.SessionView
import dev.hivens.auth.AccountStore
import dev.hivens.auth.StoredAccount
import dev.hivens.accounts.provider.api.SessionData

/** [this] as a widget may read it, an account of [provider]: the name and the uuid, nothing secret. */
fun SessionData.toView(provider: String): SessionView =
    SessionView(name = playerName, uuid = uuid, providerKey = provider, offline = offline)

/** The id the store keeps the account of this session under, within its provider. */
internal val SessionData.accountId: String get() = uuid.ifBlank { playerName }

/**
 * The provider whose stored account [session] is, matched by the account's id, or [guess]
 * where no stored account matches. Two providers can share an id, and [guess] tells them
 * apart. A name alone is no match: two providers may each have a player of that name, and
 * a session taken for another provider's would be sent to it. An offline identity is
 * offline's. Reads the account list, so off the main thread.
 */
fun providerOf(session: SessionData, accounts: AccountStore, guess: (SessionData) -> String): String {
    if (session.offline) return AccountKeys.OFFLINE
    val guessed = guess(session)
    val having = accounts.listAccounts().filter { it.accountId == session.accountId }.map { it.providerId }
    return if (guessed in having) guessed else having.firstOrNull() ?: guessed
}

/**
 * [account] as a widget reads it, with what [session], its stored session, knows
 * better: the name, the uuid, and whether it holds a token at all.
 * The token itself stays here.
 */
internal fun accountView(account: StoredAccount, session: SessionData? = null): AccountView =
    AccountView(
        providerKey = account.providerId,
        accountId   = account.accountId,
        name        = session?.playerName?.takeIf { it.isNotBlank() } ?: account.username.ifBlank { account.displayName },
        uuid        = session?.uuid?.takeIf { it.isNotBlank() } ?: account.uuid,
        // The profile has always called a token this short no session at all.
        online      = (session?.accessToken?.length ?: 0) > 10,
    )

/**
 * Whether a login that returned this session, rather than raising a second-factor
 * demand, shows the account no longer answers to one.
 *
 * Only a session that is not itself the product of a code does. The provider keeps
 * the session a code unlocked in a short cache and hands it back to the next login
 * under the same credentials, with no request made: that login does not raise the
 * demand, yet the account is as gated as it was. Clearing the flag on it released the
 * gate for good, and later launches signed in silently until one met the demand again.
 */
internal fun SessionData.provesNoSecondFactor(): Boolean = !twoFactor
