package dev.hivens.news.packs

import dev.hivens.catalogue.api.PackSources
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsPage
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.slf4j.LoggerFactory
import java.time.OffsetDateTime

/**
 * The newest build of each pack a source publishes, for the packs played last. One entry a pack, whether the build is
 * installed or not: what came out is news either way. The sources asked are the ones the packs came from.
 */
internal class PacksFeed(private val packs: PackRepository, private val sources: PackSources) : NewsFeed {

    override suspend fun page(page: Int): NewsPage {
        if (page > 1) return NewsPage(emptyList())
        // Two copies of one pack are one piece of news, about the copy played last.
        val asked = packs.list().sortedByDescending { maxOf(it.lastPlayedEpochOrZero, it.createdAtEpoch) }.distinctBy { it.packRef.origin to it.packRef.id }.take(MOST)
        val items = coroutineScope { asked.map { pack -> async { entry(pack) } }.awaitAll() }
        return NewsPage(items.filterNotNull().sortedByDescending { it.dateEpochSeconds })
    }

    private suspend fun entry(pack: PackInstance): NewsItem? {
        val listing = sources.listing(pack.packRef.origin.id) ?: return null
        val build = try {
            listing.versions(pack.packRef.id).filter { it.epochSeconds > 0L }.maxByOrNull { it.epochSeconds }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.debug("The builds of {} could not be read, so it has no news", pack.packRef.id, e)
            null
        } ?: return null
        return NewsItem(
            id = "${pack.id}:${build.id}",
            title = "${pack.displayName} ${build.label}",
            dateEpochSeconds = build.epochSeconds,
            imageUrl = pack.bannerUrl,
            text = build.changelog?.let(::firstWords),
            packId = pack.id,
        )
    }

    private val ProjectBuild.epochSeconds: Long get() = runCatching { OffsetDateTime.parse(datePublished).toEpochSecond() }.getOrDefault(0L)

    internal companion object {
        private val log = LoggerFactory.getLogger(PacksFeed::class.java)

        /** How many packs are asked about: the news is of what a person plays, and every one is a request. */
        private const val MOST = 10
        private const val WORDS = 200
        private val Marker = Regex("""^([-*+>]|\d+\.)\s+""")
        private val Link = Regex("""\[([^]]*)]\([^)]*\)""")
        private val Emphasis = Regex("""[*_`~]+""")
        private val Silent = listOf("#", "<", "![", "|", "```")

        /** The first line of the Markdown [notes] that says something, without its marks. Headings, pictures and tables are passed over. */
        fun firstWords(notes: String): String? = notes.lineSequence()
            .map { it.trim() }
            .filterNot { line -> Silent.any(line::startsWith) }
            .map { it.replace(Marker, "").replace(Link, "$1").replace(Emphasis, "").trim() }
            .firstOrNull { line -> line.any(Char::isLetter) }
            ?.take(WORDS)
    }
}
