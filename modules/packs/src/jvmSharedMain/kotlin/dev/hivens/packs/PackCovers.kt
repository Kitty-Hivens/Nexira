package dev.hivens.packs

import dev.hivens.packs.api.PackArt
import dev.hivens.packs.sources.PackArtResolver
import dev.hivens.packs.api.PackInstance
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

/**
 * The pictures of every pack in [packs]. What is known without asking stands at once, and what [art] resolves replaces
 * it. A pack whose source did not answer is asked about again after [retryAfter], [TRIES] times and each time twice as late,
 * since a source that lost the pack never will. A change of the packs and [askAgain] start over.
 */
class PackCovers(
    packs: StateFlow<List<PackInstance>>,
    private val art: PackArtResolver,
    scope: CoroutineScope,
    private val retryAfter: Duration = 5.minutes,
) {
    private val _resolved = MutableStateFlow<Map<String, PackArt>>(emptyMap())

    /** The pictures resolved so far, by pack id. */
    val resolved: StateFlow<Map<String, PackArt>> = _resolved.asStateFlow()

    private val asks = MutableStateFlow(0)

    init {
        scope.launch {
            combine(packs, asks) { all, _ -> all }.collectLatest { all ->
                resolve(all)
                repeat(TRIES) { tried ->
                    if (all.all(art::answered)) return@collectLatest
                    delay(retryAfter * (1 shl tried))
                    resolve(all)
                }
            }
        }
    }

    /** Asks about the packs whose source has not answered, for when a source was brought in. */
    fun askAgain() = asks.update { it + 1 }

    fun of(pack: PackInstance): PackArt = _resolved.value[pack.id] ?: art.cached(pack) ?: PackArt.NONE

    private suspend fun resolve(all: List<PackInstance>) = coroutineScope {
        val turns = Semaphore(AT_ONCE)
        all.forEach { pack ->
            launch {
                val cover = turns.withPermit { art.resolve(pack) }
                _resolved.update { it + (pack.id to cover) }
            }
        }
    }

    private companion object {
        const val AT_ONCE = 4
        const val TRIES = 4
    }
}
