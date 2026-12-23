package dev.hivens.packs.sources

import dev.hivens.catalogue.api.PackSources
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.SourceOperation
import dev.hivens.packs.api.SourcePackWork
import kotlinx.coroutines.CancellationException
import org.slf4j.LoggerFactory

/** Where a pack's source stands. */
sealed interface SourceStatus {
    /**
     * The pack has no source to ask: one of the core's own origins, a pack made in the
     * launcher, imported or detached, or an old record from before sources were modules.
     */
    data object None : SourceStatus

    /** The pack's source is known by its id, and no module that is loaded brings it. */
    data class Missing(val origin: PackOrigin) : SourceStatus

    /** The pack's source is loaded, and [work] is what it can do. */
    data class Loaded(val work: SourcePackWork) : SourceStatus
}

/**
 * The sources packs are installed from, updated through and reattached to, by the id the
 * pack records carry.
 *
 * [lookup] answers the work of a loaded source and null for one that is not. It is asked
 * at every question, so a module brought in, taken away or loaded again is what the next
 * one reads.
 */
class SourceWorks(private val lookup: (PackOrigin) -> SourcePackWork? = { null }) {
    private val log = LoggerFactory.getLogger(SourceWorks::class.java)

    /**
     * Where the source of a pack from [origin] stands. A source whose own code fails while
     * it is looked up, an exception or a class its module cannot link, is logged and taken
     * as missing, so one broken module does not take the others with it. Cancellation and
     * an error of the virtual machine are not the source's to answer for and go on.
     */
    fun status(origin: PackOrigin): SourceStatus {
        if (origin in PackOrigin.Reserved) return SourceStatus.None
        val work = try {
            lookup(origin)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("The source '{}' could not be looked up, and it is taken as missing", origin, e)
            null
        } catch (e: LinkageError) {
            log.warn("The source '{}' could not be linked, and it is taken as missing", origin, e)
            null
        }
        return work?.let(SourceStatus::Loaded) ?: SourceStatus.Missing(origin)
    }

    /** The work of the loaded source of [origin], or null where it is not loaded or the pack has none. */
    fun work(origin: PackOrigin): SourcePackWork? = (status(origin) as? SourceStatus.Loaded)?.work

    companion object {
        /** A loaded source that only lists, and does nothing to the packs it lists. */
        val ListingOnly: SourcePackWork = object : SourcePackWork {}

        /**
         * The sources the catalogue lists, asked through [sources] at every question. A source whose listing brings no
         * work only lists. With no catalogue brought in, every source is missing.
         */
        fun listedBy(sources: () -> PackSources?): SourceWorks = SourceWorks { origin ->
            sources()?.listing(origin.id)?.let { it as? SourcePackWork ?: ListingOnly }
        }

        /** Sources that answer with [works] and nothing else, for a composition that knows them up front. */
        fun of(vararg works: Pair<PackOrigin, SourcePackWork>): SourceWorks {
            val byOrigin = works.toMap()
            return SourceWorks { origin -> byOrigin[origin] }
        }
    }
}

/** Something was asked of a pack's source that it could not do, and nothing was done. */
sealed class SourceRefusedException(val origin: PackOrigin, message: String) : IllegalStateException(message)

/** The source of a pack from [origin] is known by its id, and no module that is loaded brings it. Nothing was done. */
class SourceMissingException(origin: PackOrigin) :
    SourceRefusedException(origin, "the source '$origin' this pack comes from is not loaded, so nothing was done")

/** The source [origin] is loaded and cannot do [operation]: its work holds none. Nothing was done. */
class SourceCannotException(origin: PackOrigin, val operation: SourceOperation) :
    SourceRefusedException(origin, "the source '$origin' cannot ${operation.name.lowercase()} its packs, so nothing was done")
