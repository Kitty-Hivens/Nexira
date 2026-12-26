package dev.hivens.worlds

import dev.hivens.worlds.api.ServerStatus
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.slf4j.LoggerFactory
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/** What the servers somebody asked about answered last. None is asked by itself, none twice within [FRESH] of its answer, and none that waits is asked a second time. */
internal class ServerStatuses(
    private val scope: CoroutineScope,
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val clock: TimeSource = TimeSource.Monotonic,
    private val question: (String) -> ServerStatus.Online = ServerPing()::ask,
) {
    private val held = MutableStateFlow<Map<String, ServerStatus>>(emptyMap())
    private val answered = HashMap<String, TimeMark>()
    private val under = HashSet<String>()
    private var wanted = emptySet<String>()

    /** A long list is asked a few at a time. */
    private val turns = Semaphore(AT_ONCE)

    val all: StateFlow<Map<String, ServerStatus>> = held.asStateFlow()

    /** Asks each of [addresses], and none of those before them that has not had its turn. What it answered before stays until the new answer. */
    fun ask(addresses: Collection<String>) {
        val due = synchronized(under) {
            wanted = addresses.filterTo(LinkedHashSet()) { it.isNotBlank() }
            wanted.filter { it !in under && answered[it]?.let { at -> at.elapsedNow() < FRESH } != true }.also(under::addAll)
        }
        if (due.isEmpty()) return
        held.update { known -> due.associateWith { ServerStatus.Asking } + known }
        due.forEach { address ->
            scope.launch(io) {
                turns.withPermit {
                    val answer = if (synchronized(under) { address in wanted }) put(address) else null
                    held.update { known -> if (answer != null) known + (address to answer) else if (known[address] == ServerStatus.Asking) known - address else known }
                    synchronized(under) {
                        under -= address
                        if (answer != null) answered[address] = clock.markNow()
                    }
                }
            }
        }
    }

    /** Null where nothing can be said of it: a server that plays is not to be called silent. */
    private fun put(address: String): ServerStatus? = try {
        question(address)
    } catch (e: ServerPing.ElsewherePerhaps) {
        log.debug("Whether {} answers is not known ({})", address, e.message)
        null
    } catch (e: IOException) {
        log.debug("{} did not answer ({})", address, e.message)
        ServerStatus.Silent
    }

    internal companion object {
        val FRESH = 20.seconds
        const val AT_ONCE = 8
        private val log = LoggerFactory.getLogger(ServerStatuses::class.java)
    }
}
