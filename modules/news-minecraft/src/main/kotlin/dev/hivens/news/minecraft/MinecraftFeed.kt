package dev.hivens.news.minecraft

import dev.hivens.http.HttpClientProvider
import dev.hivens.news.api.NewsFeed
import dev.hivens.news.api.NewsItem
import dev.hivens.news.api.NewsPage
import dev.hivens.transfer.metadataTimeout
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The releases of the Java edition and its news, newest first, all of it one page. Two GETs of public files, the ones
 * Mojang's own launcher reads, which say nothing of the person or the machine. One of them failing leaves the other.
 */
class MinecraftFeed(private val clients: HttpClientProvider) : NewsFeed {

    override suspend fun page(page: Int): NewsPage {
        if (page > 1) return NewsPage(emptyList())
        return coroutineScope {
            val releases = async { runCatching { releases(read("$BASE/v2/javaPatchNotes.json")) } }
            val news = async { runCatching { news(read("$BASE/v2/news.json")) } }
            val both = listOf(releases.await(), news.await())
            both.first().exceptionOrNull()?.takeIf { both.all { it.isFailure } }?.let { throw it }
            NewsPage(both.flatMap { it.getOrDefault(emptyList()) }.sortedByDescending { it.dateEpochSeconds })
        }
    }

    private suspend fun read(url: String): String {
        val response = clients.current.get(url) { metadataTimeout() }
        check(response.status.isSuccess()) { "GET $url -> HTTP ${response.status}" }
        return response.bodyAsText()
    }

    internal companion object {
        private const val BASE = "https://launchercontent.mojang.com"
        private const val JAVA = "Minecraft: Java Edition"
        private const val ARTICLES = "https://www.minecraft.net/en-us/article/minecraft-java-edition-"
        private val json = Json { ignoreUnknownKeys = true; coerceInputValues = true }

        /** The releases of [document], without its snapshots and candidates. */
        fun releases(document: String): List<NewsItem> = json.decodeFromString(PatchNotes.serializer(), document).entries
            .filter { it.type == "release" }
            .map { NewsItem(id = "release:${it.id}", title = it.title, dateEpochSeconds = seconds(it.date), imageUrl = it.image?.address(), url = ARTICLES + it.version.replace('.', '-'), text = it.shortText?.line()) }

        /** What [document] says of the Java edition. The rest of it is other games and the shop. */
        fun news(document: String): List<NewsItem> = json.decodeFromString(News.serializer(), document).entries
            .filter { it.category == JAVA }
            .map { NewsItem(id = "news:${it.id}", title = it.title.trim(), dateEpochSeconds = seconds(it.date), imageUrl = (it.newsPageImage ?: it.playPageImage)?.address(), url = it.readMoreLink?.takeIf { link -> link.startsWith("https://") }, text = it.text?.line()) }

        private fun Picture.address(): String? = url.takeIf { it.startsWith("/") }?.let { BASE + it }

        private fun String.line(): String? = replace(Regex("\\s+"), " ").trim().ifEmpty { null }

        /** The patch notes date to the second and the news to the day. */
        private fun seconds(date: String): Long =
            runCatching { Instant.parse(date).epochSecond }.recoverCatching { LocalDate.parse(date.take(10)).atStartOfDay(ZoneOffset.UTC).toEpochSecond() }.getOrDefault(0L)
    }

    @Serializable
    private class PatchNotes(val entries: List<Release> = emptyList())

    @Serializable
    private class Release(val id: String, val title: String, val version: String = "", val type: String = "", val date: String = "", val image: Picture? = null, val shortText: String? = null)

    @Serializable
    private class News(val entries: List<Article> = emptyList())

    @Serializable
    private class Article(
        val id: String,
        val title: String,
        val category: String = "",
        val date: String = "",
        val text: String? = null,
        val newsPageImage: Picture? = null,
        val playPageImage: Picture? = null,
        val readMoreLink: String? = null,
    )

    @Serializable
    private class Picture(val url: String = "")
}
