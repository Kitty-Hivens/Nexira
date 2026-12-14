package dev.hivens.accounts

import dev.hivens.accounts.api.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * A sign-out asked for in one window and not yet answered, one per window. It outlives whatever asked it, since that is
 * often a part the answer takes away: an account section that leaves once its account is gone, whose own question would
 * go with it and leave the session standing with no answer ever seen. Closes itself once nobody is signed in, so a
 * sign-out made somewhere else does not leave it asking about a session that is gone.
 */
internal class SignOutQuestion(session: StateFlow<SessionState>, scope: CoroutineScope, private val signOut: () -> Unit) {
    private val state = MutableStateFlow(false)

    /** True while a sign-out waits for the person's answer. */
    val asked: StateFlow<Boolean> = state.asStateFlow()

    init {
        scope.launch { session.collect { if (it !is SessionState.SignedIn) state.value = false } }
    }

    fun ask() {
        state.value = true
    }

    /** Closes the question, and signs out on [yes]. */
    fun answer(yes: Boolean) {
        state.value = false
        if (yes) signOut()
    }
}
