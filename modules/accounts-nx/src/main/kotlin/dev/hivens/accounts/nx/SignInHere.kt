package dev.hivens.accounts.nx

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.hivens.accounts.api.SignInFlow
import kotlin.reflect.KClass

/**
 * Which provider's form the card shows, and the sign-in asked for in it. Held by what opens the card, so a card closed
 * over a sign-in finds it as it is when it opens again.
 */
@Stable
internal class SignInHere {
    /** The provider whose form is open, null for none picked. */
    var picked: String? by mutableStateOf(null)

    /** The name typed into the form. The password is not held: it goes with the form. */
    val login: MutableState<String> = mutableStateOf("")

    /** The provider asked here and not answered yet. A sign-in that worked leaves no flow behind, and neither does one given up. */
    var asked: String? = null
        private set
    private var seen: KClass<out SignInFlow>? = null

    /** The person gave the sign-in up, so its flow going away is no success. */
    fun giveUp() {
        asked = null
        seen = null
    }

    /**
     * Follows [flows] while the card is [open] or closed over a sign-in asked in it. Answers whether the card has to open:
     * the provider refused, or wants something of the person, while it was closed.
     */
    fun follow(flows: Map<String, SignInFlow>, open: Boolean): Boolean {
        val key = asked ?: (if (open) flows.entries.firstOrNull { it.value !is SignInFlow.Failed }?.key else null) ?: return false
        val flow = flows[key]
        if (flow == null) {
            giveUp()
            picked = null
            login.value = ""
            return false
        }
        asked = key
        picked = key
        val news = flow::class != seen
        seen = flow::class
        // What went wrong stays in the form until the person types over it, which takes the flow away.
        if (flow is SignInFlow.Failed) giveUp()
        return !open && news && flow != SignInFlow.Working
    }
}
