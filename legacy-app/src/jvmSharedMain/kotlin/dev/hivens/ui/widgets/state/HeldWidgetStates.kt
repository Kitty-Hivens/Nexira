package dev.hivens.ui.widgets.state

import dev.hivens.widget.api.WidgetStates
import org.slf4j.LoggerFactory
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The widgets' state in [store] as the host hands it to the modules that arrange the interface, and the widgets they
 * hold beside the document, which the state collector keeps ([held]).
 */
class HeldWidgetStates(private val store: WidgetStateStore) : WidgetStates {

    private val holds = CopyOnWriteArrayList<suspend () -> Set<String>>()

    override fun copy(from: String, to: String) = store.copy(from, to)

    override fun hold(held: suspend () -> Set<String>): AutoCloseable {
        holds += held
        return AutoCloseable { holds.remove(held) }
    }

    /**
     * Every widget a hold names now, or null where one could not say: a module whose code failed may hold what the
     * person would lose, so nothing is let go of that round.
     */
    suspend fun held(): Set<String>? {
        val all = HashSet<String>()
        holds.forEach { hold ->
            try {
                all += hold()
            } catch (e: Exception) {
                log.warn("A module could not say which widgets it holds, so no widget's state is let go of this time", e)
                return null
            }
        }
        return all
    }

    private companion object {
        val log = LoggerFactory.getLogger(HeldWidgetStates::class.java)
    }
}
