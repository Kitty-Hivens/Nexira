package dev.hivens.accounts.provider.api

import dev.hivens.accounts.api.AccountAppearances
import dev.hivens.module.api.ModuleContribution
import dev.hivens.services.LevelServices

/**
 * A service people have accounts with: signing in there, how an account looks and what dresses it. One per service,
 * brought by the module that speaks to it.
 *
 * [provider] is the id the stored accounts and the packs' records name it by, lowercase, so it never changes. An id a
 * module compiled into the launcher brings is refused to every other, and of two modules bringing the same id the first
 * wins.
 *
 * Carried like any other contribution: a jar lists it as a service under this interface's name,
 * `META-INF/services/dev.hivens.accounts.provider.api.AccountProviderContribution`, and names [AccountProviderApi.ID] in
 * its manifest's `Nexira-Module-Requires`. A module compiled into the launcher lists it among its contributions. The
 * accounts module takes every one the modules brought in carry, and nothing else signs anybody in.
 */
interface AccountProviderContribution : ModuleContribution {
    /** The service as a stored account and a pack's record name it, lowercase. The id of what [open] answers with. */
    val provider: String

    /** Where it stands among the others, the lowest first: which one fronts the launcher and which form is offered first. */
    val rank: Int get() = Int.MAX_VALUE

    /**
     * What answers for the service, made once for the app, or null where this build or its configuration has nothing to sign
     * in with. [services] are the app level's services as the module that brings it sees them, and [kept] are the stored
     * sessions of this service's own accounts and no other's.
     */
    fun open(services: LevelServices, kept: KeptSessions): AccountProvider?
}

/** The stored sessions of one provider's accounts. */
fun interface KeptSessions {
    /** The session of the account with this id, its uuid or its name where it has none, tokens and all, or null. */
    fun of(accountId: String): SessionData?
}

/** What an [AccountProviderContribution] opens. */
class AccountProvider(
    val auth: AuthProvider,
    /** How its accounts look, or null where the service says nothing of it. */
    val appearances: AccountAppearances? = null,
    /** What puts a skin or a cape on them, or null where nothing does. */
    val skins: SkinUploader? = null,
)
