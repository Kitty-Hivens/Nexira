package dev.hivens.accounts

import dev.hivens.accounts.provider.api.AccountProvider
import dev.hivens.accounts.provider.api.AccountProviderContribution
import dev.hivens.accounts.provider.api.KeptSessions
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.ofKind
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.StateFlow
import org.slf4j.LoggerFactory
import java.util.Collections
import java.util.IdentityHashMap

/**
 * The providers the modules brought in, opened: every [AccountProviderContribution] in [taken], by its rank.
 *
 * A provider is opened once for the app, the first time the providers are asked for, with the services its own module
 * sees and the stored sessions of its own accounts. One whose module leaves goes with it, and one whose module is loaded
 * again is opened again.
 *
 * A provider is left out, and logged with the reason, when its id is one a module compiled into the launcher brings
 * ([compiledIn]) and the module bringing it is not that one, when another module already brought the id, when what it
 * opens calls itself by another id, and when its own code throws or cannot link. One that could not be opened is not
 * tried again until its module brings another instance of it. One that has nothing to sign in with says so by opening
 * nothing, and is left out quietly.
 */
internal class AccountShelf(
    private val taken: StateFlow<List<TakenContribution<ModuleContribution>>>,
    /** The stored session of an account, by its provider and its id there. */
    private val keptOf: (provider: String, accountId: String) -> SessionData?,
    compiledIn: List<TakenContribution<ModuleContribution>> = emptyList(),
) {
    private val opened = IdentityHashMap<AccountProviderContribution, AccountProvider>()

    /** Those that opened nothing, kept until their module brings another instance. */
    private val closed: MutableSet<AccountProviderContribution> = Collections.newSetFromMap(IdentityHashMap())

    /** Those whose id another module had brought, so each is told of once. */
    private val second: MutableSet<AccountProviderContribution> = Collections.newSetFromMap(IdentityHashMap())

    private val compiledIds: Map<String, String> = compiledIn.ofKind<AccountProviderContribution>().mapNotNull { each ->
        guarded("read the account provider of '${each.moduleId}'") { each.item.provider to each.moduleId }
    }.toMap()

    /** The providers there are now, by rank. */
    fun providers(): List<AccountProvider> = synchronized(opened) {
        val brought = taken.value.ofKind<AccountProviderContribution>()
        opened.keys.retainAll { kept -> brought.any { it.item === kept } }
        closed.retainAll { kept -> brought.any { it.item === kept } }
        second.retainAll { kept -> brought.any { it.item === kept } }
        val seen = HashSet<String>()
        brought.sortedBy { each -> guarded("read the rank of the account provider of '${each.moduleId}'") { each.item.rank } ?: Int.MAX_VALUE }
            .mapNotNull { each -> open(each, seen) }
    }

    private fun open(each: TakenContribution<AccountProviderContribution>, seen: MutableSet<String>): AccountProvider? {
        if (each.item in closed) return null
        val id = guarded("read the account provider of '${each.moduleId}'") { each.item.provider } ?: return null
        if (!seen.add(id)) {
            if (second.add(each.item)) leftOut(each, "another module already brought '$id'")
            return null
        }
        opened[each.item]?.let { return it }
        val provider = guarded("open the account provider of '${each.moduleId}'") {
            val claimedBy = compiledIds[id]
            if (claimedBy != null && claimedBy != each.moduleId) {
                leftOut(each, "'$id' is brought by '$claimedBy', which is compiled into the launcher")
            } else {
                each.item.open(each.services, KeptSessions { accountId -> keptOf(id, accountId) })
                    ?.let { if (it.auth.id == id) it else leftOut(each, "it is brought as '$id' and calls itself '${it.auth.id}'") }
            }
        }
        if (provider == null) {
            closed += each.item
            seen -= id
        } else {
            opened[each.item] = provider
        }
        return provider
    }

    private fun leftOut(each: TakenContribution<AccountProviderContribution>, why: String): AccountProvider? {
        log.warn("The account provider of '{}' is left out: {}", each.moduleId, why)
        return null
    }

    private companion object {
        val log = LoggerFactory.getLogger(AccountShelf::class.java)

        inline fun <T> guarded(what: String, block: () -> T?): T? = try {
            block()
        } catch (e: Throwable) {
            if (e is CancellationException || !(e is Exception || e is LinkageError)) throw e
            log.warn("Could not {}, and it is left out", what, e)
            null
        }
    }
}
