package dev.hivens.ui.logic

import dev.hivens.auth.AccountStore
import dev.hivens.core.data.PackAuthRequirement
import dev.hivens.core.diag.ActionRing
import dev.hivens.core.launch.LaunchLogEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Marks the SmartyCraft account as one that answers to a second factor the first time a launch runs into the gate, for
 * the whole run of the process, whatever the interface draws. The flag is what stops later launches from logging in
 * again, and a login invalidates the session the person unlocked with a code, so a session restored from disk, written
 * before the flag existed, would otherwise keep the launcher signing in again and breaking itself.
 */
class TwoFactorMarks(private val events: SharedFlow<LaunchLogEvent>, private val accounts: AccountStore) {
    /** Starts listening on [scope], until it is cancelled. */
    fun start(scope: CoroutineScope) {
        scope.launch {
            events.collect { event ->
                if (event !is LaunchLogEvent.TwoFactorDetected) return@collect
                runCatching {
                    withContext(Dispatchers.IO) { accounts.markTwoFactor(PackAuthRequirement.SmartyCraft.PROVIDER_KEY) }
                }.onSuccess { ActionRing.record("Launch met the second factor: the SmartyCraft account is marked") }
            }
        }
    }
}
