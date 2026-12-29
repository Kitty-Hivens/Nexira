package dev.hivens.accounts

import dev.hivens.accounts.api.AccountAppearance
import dev.hivens.accounts.api.AccountAppearances
import dev.hivens.accounts.api.AccountName
import dev.hivens.accounts.provider.api.AccountProvider
import dev.hivens.accounts.provider.api.AccountProviderContribution
import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.accounts.provider.api.NameAuthProvider
import dev.hivens.accounts.provider.api.SkinUploader

/**
 * The providers this build signs in with, by [AuthProvider.id], as they are when asked: one whose module leaves is gone.
 *
 * A service of the accounts module, over the [AccountProviderContribution]s the modules brought. An account of a provider
 * that is not among them stays stored and is signed in by nobody.
 */
class AuthProviderRegistry(
    /** The providers opened, in the order of their rank. */
    private val opened: () -> List<AccountProvider>,
) : AccountAppearances {

    /** The same providers for good, each with nothing but its sign-in. */
    constructor(providers: List<AuthProvider>) : this(always(providers.map { AccountProvider(it) }))

    operator fun get(id: String): AuthProvider? = find(id)?.auth

    operator fun contains(id: String): Boolean = find(id) != null

    val all: List<AuthProvider> get() = opened().map { it.auth }

    /** The provider a name alone is enough for, or null where this build carries none. */
    val byName: NameAuthProvider? get() = all.firstNotNullOfOrNull { it as? NameAuthProvider }

    /** The first provider whose accounts are a licence of the game, or null where this build carries none. */
    val licensed: AuthProvider? get() = all.firstOrNull { it.licensed }

    /**
     * How soon an account of [id] fronts the launcher, the lowest first, or null where it is none of the providers: those
     * whose accounts are a licence of the game before the others, and each in the order they are offered in.
     */
    fun faceOrderOf(id: String): Int? = all.sortedBy { !it.licensed }.indexOfFirst { it.id == id }.takeIf { it >= 0 }

    /** What dresses the accounts of [id], or null where nothing does. */
    fun skinsOf(id: String): SkinUploader? = find(id)?.skins

    /** Asked of the account's own provider. One that has nobody to ask answers that nothing is known. */
    override suspend fun of(account: AccountName, again: Boolean): AccountAppearance =
        find(account.provider)?.appearances?.of(account, again) ?: AccountAppearance()

    private fun find(id: String): AccountProvider? = opened().firstOrNull { it.auth.id == id }
}

private fun always(providers: List<AccountProvider>): () -> List<AccountProvider> = { providers }
