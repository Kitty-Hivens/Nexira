package dev.hivens.mottie

import dev.hivens.accounts.AccountTrouble
import dev.hivens.accounts.AccountsHost
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/** What went wrong with the accounts and still stands, for the card with who is playing to say. */
internal object Troubles : AccountsHost {
    private val log = LoggerFactory.getLogger(Troubles::class.java)

    // One at a time and in the order they were made: two choices turned quickly end as the last of them.
    private val writing = CoroutineScope(Dispatchers.IO.limitedParallelism(1))
    private val _standing = MutableStateFlow<Set<AccountTrouble>>(emptySet())
    val standing: StateFlow<Set<AccountTrouble>> = _standing.asStateFlow()

    override fun failed(trouble: AccountTrouble, cause: Throwable) {
        log.error("Accounts: {} failed", trouble, cause)
        _standing.update { it + trouble }
    }

    override fun cleared(trouble: AccountTrouble) = _standing.update { it - trouble }

    override fun persist(what: String, write: () -> Unit) {
        writing.launch { runCatching(write).onFailure { log.warn("Could not save {}", what, it) } }
    }

    // Nothing here asks about a certificate, so the sign-in fails as any refusal does.
    override fun certificateRefused(retry: () -> Unit): Boolean = false
}
