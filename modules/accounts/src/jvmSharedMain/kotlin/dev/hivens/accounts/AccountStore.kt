package dev.hivens.accounts

import dev.hivens.accounts.provider.api.SessionData

/** Non-secret summary of a stored account, for the account-manager UI. */
data class StoredAccount(
    val providerId: String,
    val accountId: String,
    val username: String,
    val uuid: String,
    val displayName: String,
)

/**
 * The accounts a person signed in with, each with its secrets. The module's own: another module reads an account
 * through the keys and the APIs, which hand out no token. [CredentialsManager] is the one that keeps them.
 */
interface AccountStore {
    /**
     * Whether the secrets go to a file of the launcher's own, which any program of the person's could open, and not to
     * the system's keyring. Opens what they are kept in, so it is asked off the main thread.
     */
    val keepsInFile: Boolean get() = false

    /** The active account's session, or null when none is signed in. */
    fun load(): SessionData?

    /**
     * The session for [providerId]'s account, or null when not signed in with
     * that provider. Lets the launch pick the account matching the content's
     * required provider, since the accounts of several are live at once.
     */
    fun accountFor(providerId: String): SessionData?

    /**
     * Brings an account already stored for [providerId] up to [session], minted by
     * a sign-in the launch made itself. Stores nothing for an account that is not
     * stored, so a sign-in the user chose not to remember stays unremembered, and
     * never changes which account is active.
     *
     * A login may mint a new uid and retire the previous one, so a store
     * left on the uid of its first sign-in signs every later action, a skin upload
     * among them, with one the server has already dropped.
     */
    fun refreshStored(providerId: String, session: SessionData)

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
     * account wins; otherwise an account that is a licence of the game does, and then
     * the order the providers are offered in, never whichever account was saved last. An account whose provider this build does
     * not carry fronts nothing. Callers recompute it on add/remove so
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
