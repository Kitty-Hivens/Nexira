package dev.hivens.packs.sources

import dev.hivens.pack.content.PackPictures
import dev.hivens.packs.api.PackArt
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory

/**
 * Native cover (icon + banner) for an installed instance.
 *
 * What the source answered on an earlier run ([PackArtMemory]), or without one the art
 * captured at install time ([PackInstance.iconUrl]/[PackInstance.bannerUrl]), is what
 * shows first, with no network, but it is not the last word: the source is still asked
 * once per `(origin, id)` per resolver life, and a field it answers replaces the
 * captured one. A pack that gained an icon after it was installed, or
 * whose author swapped the banner, otherwise kept what it had on the day of the
 * install. The source answers through its [SourcePackWork.art], a cheap read of what
 * it publishes for the pack and not its whole page. A failed or source-less lookup
 * leaves the captured art, or [PackArt.NONE], and the UI keeps the pixel art.
 *
 * Only an answer is memoised. A lookup that failed, or was cancelled because the
 * card scrolled away, says nothing about the pack, and written down as NONE it
 * kept the placeholder up until the next start. A source whose module is not loaded
 * says nothing either, so it is asked again once its module is.
 *
 * A pack detached into a Local one is asked about at the source it was detached
 * from ([PackInstance.forkedFrom]). Asked by its own reference it named a Local
 * pack, which has no source to answer, and a detached pack lost the cover its
 * source still publishes. The answer is the source's, so it is shared with an
 * install of that same pack, and what each record captured is laid over it per
 * instance.
 *
 * Last come the pictures the pack carries in its own folder ([PackPictures]), which
 * [folderOf] finds. A pack imported from a file has no source and nothing captured, and
 * its folder is where its icon is. [resolve] reads them once per folder per resolver life,
 * and they are never written into a record, whose address would break when the data folder moves.
 */
class PackArtResolver(
    private val sources: SourceWorks,
    private val memory: PackArtMemory = PackArtMemory.None,
    private val folderOf: (PackInstance) -> Path? = { null },
) {
    private val log = LoggerFactory.getLogger(PackArtResolver::class.java)
    private val cache = ConcurrentHashMap<String, PackArt>()
    private val carried = ConcurrentHashMap<Path, PackArt>()

    /** What earlier runs were answered, with this run's answers laid over it. */
    private val remembered: ConcurrentHashMap<String, PackArt> by lazy { ConcurrentHashMap(memory.load()) }

    /**
     * The answer when it is already known: a lookup this resolver has already made,
     * one an earlier run made, art captured at install, or what a [resolve] read in
     * the pack's folder. Null means none of them. Never reads the folder itself.
     *
     * Exists so a reader can seed with it before suspending. [resolve] answers a
     * warm pack immediately too, but only after a dispatcher hop, and a hop is a
     * frame, long enough to paint the pixel placeholder and replace it, on
     * every mount, for art that was never in doubt.
     */
    fun cached(instance: PackInstance): PackArt? =
        (published(instance) ?: PackArt.NONE).over(folderOf(instance)?.let(carried::get)).takeIf { it != PackArt.NONE || known(instance) != null }

    /** [cached] without the pack's own folder: what a record may write down, since it is an address that stays. */
    fun published(instance: PackInstance): PackArt? = known(instance)?.over(instance) ?: captured(instance)

    private fun known(instance: PackInstance): PackArt? = keyOf(instance).let { cache[it] ?: remembered[it] }

    /** Whether the source has answered for this pack this run, so [resolve] would not ask again. */
    fun answered(instance: PackInstance): Boolean = cache.containsKey(keyOf(instance))

    /** One expression, so the reader and the writer cannot drift apart. */
    private fun keyOf(instance: PackInstance): String =
        sourceOf(instance).let { "${it.origin}:${it.id}" }

    /** Where the pack's art is published: the source it was detached from, or its own. */
    private fun sourceOf(instance: PackInstance): PackReference = instance.forkedFrom ?: instance.packRef

    private fun captured(instance: PackInstance): PackArt? =
        if (instance.iconUrl != null || instance.bannerUrl != null) PackArt(instance.iconUrl, instance.bannerUrl) else null

    /** The source's answer field by field, falling back to what the record captured where it has none. */
    private fun PackArt.over(instance: PackInstance): PackArt =
        PackArt(iconUrl ?: instance.iconUrl, bannerUrl ?: instance.bannerUrl)

    private fun PackArt.over(other: PackArt?): PackArt =
        if (other == null) this else PackArt(iconUrl ?: other.iconUrl, bannerUrl ?: other.bannerUrl)

    /** This art with its gaps filled by what the pack's folder carries, which is not read where there are none. */
    private suspend fun PackArt.orCarried(instance: PackInstance): PackArt {
        if (iconUrl != null && bannerUrl != null) return this
        val folder = folderOf(instance) ?: return this
        val own = carried[folder] ?: withContext(Dispatchers.IO) {
            PackPictures.of(folder).let { found -> PackArt(found.icon?.toUri()?.toString(), found.banner) }
        }.also { carried[folder] = it }
        return over(own)
    }

    suspend fun resolve(instance: PackInstance): PackArt {
        val key = keyOf(instance)
        cache[key]?.let { return it.over(instance).orCarried(instance) }

        val source = sourceOf(instance)
        val fromSource = try {
            when (val status = sources.status(source.origin)) {
                is SourceStatus.Loaded -> status.work.art(source.id) ?: PackArt.NONE
                SourceStatus.None -> PackArt.NONE
                is SourceStatus.Missing -> return (published(instance) ?: PackArt.NONE).orCarried(instance)
            }.also { answer ->
                cache[key] = answer
                if (source.origin !in PackOrigin.Reserved) remember(key, answer)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Pack art lookup failed for {} ({}): {}", source.id, source.origin, e.message)
            return (published(instance) ?: PackArt.NONE).orCarried(instance)
        }
        return fromSource.over(instance).orCarried(instance)
    }

    private fun remember(key: String, answer: PackArt) {
        if (remembered.put(key, answer) == answer) return
        synchronized(memory) { memory.save(remembered.toSortedMap()) }
    }
}
