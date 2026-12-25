package dev.hivens.auth

import dev.hivens.auth.ICredentialStore
import dev.hivens.auth.SessionData

/** Non-secret summary of a stored account, for the account-manager UI. */
data class StoredAccount(
    val providerId: String,
    val accountId: String,
    val username: String,
    val uuid: String,
    val displayName: String,
)

/**
 * The account-management surface over the credential store: everything the
 * account-manager UI composes on top of [ICredentialStore]'s read slice
 * (the active session + the per-provider lookup the launch flow uses).
 * One concrete store implements it ([CredentialsManager]); consumers inject
 * this contract, never the concretion.
 */
interface AccountStore : ICredentialStore {

    /**
     * Persist [session] as the [providerId] account and, unless [makeActive] says
     * otherwise, make it active. No-op when the accessToken is blank (an offline
     * identity carries nothing to store).
     *
     * [makeActive] false is for a write that has to land without being a choice of
     * account. A refresh token the provider has just rotated is the only one that
     * still works, so it is saved, but a refresh at startup is not the user picking
     * that account, and only an interactive sign-in should move the active slot.
     */
    fun saveAccount(session: SessionData, providerId: String, makeActive: Boolean = true)

    /**
     * Records that the stored account of [providerId] that [session] is of answers to
     * a second factor, so nothing signs it in behind the user's back again.
     *
     * A flag, not a save: [saveAccount] would rewrite all three secrets and make
     * this account the active one, and meeting the 2FA gate is no reason to change
     * which account fronts the shell. No-op when no such account is stored, or
     * when the gate is already set.
     */
    fun markTwoFactor(providerId: String, session: SessionData)

    /**
     * Records that the account of [providerId] that [session] is of completed a
     * sign-in without being asked for a second factor, releasing the gate [saveAccount] otherwise keeps set.
     *
     * The gate is deliberately sticky across ordinary saves: a re-login that simply
     * arrives without the flag must not clear what a real second factor established.
     * That leaves no way back for an account whose provider later turns 2FA off, and
     * a stuck gate is not cosmetic: the account is never again signed in at the start. So the release is a separate, explicit
     * call, made only where the launcher has evidence rather than an absence: a login
     * that returned a session instead of a 2FA challenge.
     */
    fun clearTwoFactor(providerId: String, session: SessionData)

    /** Every stored account. A provider may have several, and the first of them is its active one. */
    fun listAccounts(): List<StoredAccount>

    fun activeAccountId(): String?

    /**
     * The session that should front the shell -- the "primary face". When
     * [preferredProviderId] names a provider with a signed-in account, that
     * account wins; otherwise it falls back to licence priority (Microsoft, the
     * licensed account, before SmartyCraft; unknown providers last) rather than
     * to whichever account was saved last. Callers recompute it on add/remove so
     * the face follows the choice, or the highest-priority account when the
     * chosen provider has none. An offline identity is not an account, so it
     * never wins here -- it is reconstructed separately from
     * `SettingsData.offlinePlayerName`.
     */
    fun primarySession(preferredProviderId: String? = null): SessionData?

    /**
     * The stored session of one account. An account is its provider and its id
     * together: the id is the uuid, or the player name without one, so two
     * providers can share it.
     */
    fun loadSession(providerId: String, accountId: String): SessionData?

    /**
     * Makes [accountId] the active account of [providerId]: the one [accountFor] and [primarySession] give for it.
     * The active accounts of other providers stay as they are.
     */
    fun setActive(providerId: String, accountId: String)

    /** Removes [providerId]'s account [accountId] and its secrets, and no other provider's. */
    fun removeAccount(providerId: String, accountId: String)

    /** Wipe every account's secrets and the file. */
    fun clear()
}
