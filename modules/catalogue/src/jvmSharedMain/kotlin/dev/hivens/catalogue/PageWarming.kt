package dev.hivens.catalogue

import dev.hivens.catalogue.api.CataloguePackRef
import dev.hivens.catalogue.api.ProjectRef
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * Reads a page before it is opened, for the one the reader is standing on.
 *
 * A catalogue page costs a round trip to its source, and until that lands the page is a
 * header with nothing under it. Measured on a modpack from the catalogue: the page is drawn
 * two tenths of a second after the click, and its body a second after that, all of it spent
 * waiting on the source. Opened a second time, with the answer in hand, the whole page is
 * there in a quarter of a second.
 *
 * So the answer is asked for while the pointer rests on a card. The reader hovers the thing
 * they are about to click, which gives the read a head start of however long the hand takes,
 * and a click that never comes costs one read of a source that was going to be read anyway.
 *
 * One at a time, and the last one asked for wins: a pointer crossing a list names every card
 * it passes, and only where it stops is worth reading. Nothing is read twice.
 */
class PageWarming(
    private val packSource: (origin: String) -> OpenPackSource?,
    private val packs: PackSnapshots,
    /** Reads a project into the cache its page reads, or does nothing where its source is not brought in. */
    private val readProject: suspend (ProjectRef) -> Unit,
    private val scope: CoroutineScope,
) {
    private val log = LoggerFactory.getLogger("dev.hivens.catalogue.PageWarming")

    /** What has been read already, so a pointer passing back over a card asks for nothing. */
    private val read = LinkedHashSet<String>()

    private var inFlight: Job? = null

    /** Reads [ref]'s page into the snapshot its page opens from. */
    fun pack(ref: CataloguePackRef) {
        val key = "pack|${ref.origin}|${ref.packId}"
        if (packs.details(ref.origin, ref.packId) != null) return
        start(key) {
            val source = packSource(ref.origin) ?: return@start
            // The first answer is the whole page. A source that keeps refining its answer
            // does so for a page that is open, which this is not.
            val details = source.listing.detailsStream(ref.packId).flowOn(Dispatchers.IO).first()
            packs.putDetails(ref.origin, ref.packId, details)
        }
    }

    /** Reads the project [ref] into the cache its page reads. */
    fun project(ref: ProjectRef) {
        if (ref.id.isBlank()) return
        start("project|${ref.source}|${ref.id}") { readProject(ref) }
    }

    private fun start(key: String, block: suspend () -> Unit) {
        synchronized(read) {
            if (!read.add(key)) return
            while (read.size > MAX_REMEMBERED) read.remove(read.first())
        }
        inFlight?.cancel()
        inFlight = scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A page that is not open has nothing to tell anybody, and the page itself
                // reads again when it opens. A failure here is a read that did not help.
                synchronized(read) { read.remove(key) }
                log.debug("Reading {} ahead of its page did not come back", key, e)
            }
        }
    }

    private companion object {
        /** How many pages are remembered as read, which is more than a list shows at once. */
        const val MAX_REMEMBERED = 256
    }
}
