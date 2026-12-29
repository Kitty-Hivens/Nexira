package dev.hivens.news.minecraft

import dev.hivens.http.HttpClientProvider
import dev.hivens.news.api.NewsItem
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class MinecraftFeedTest {

    private val notes = """{"version":1,"entries":[
        {"title":"Minecraft 26.4.1 Release Candidate 4","version":"26.4.1-rc-4","type":"snapshot","id":"a","date":"2026-12-16T10:00:00.000Z"},
        {"title":"Minecraft: Java Edition 26.4.1","version":"26.4.1","type":"release","id":"26-4-1","date":"2026-12-17T14:36:40.000Z","image":{"title":"x","url":"/v2/images/a.jpg"},"shortText":"No more rain!\r\n\r\nHappy mining!"}]}"""

    private val news = """{"version":1,"entries":[
        {"title":"New Year's Sale","category":"Minecraft for Windows","date":"2026-12-20","id":"ad"},
        {"title":"Frankenstein's Map ","category":"Minecraft: Java Edition","date":"2026-12-18","text":"26 maps","newsPageImage":{"url":"/v2/images/n.jpg"},"readMoreLink":"https://www.minecraft.net/article/x","id":"n"}]}"""

    private val asked = ArrayList<String>()

    private fun feed(answer: (String) -> String?) = MinecraftFeed(
        HttpClient(MockEngine { request ->
            asked += request.url.toString()
            answer(request.url.encodedPath.substringAfterLast('/'))?.let { respond(it) } ?: respond("", HttpStatusCode.ServiceUnavailable)
        }).let { client -> HttpClientProvider { client } },
    )

    @Test
    fun `releases and the news of the Java edition come as one page, newest first, without snapshots and other games`() = runTest {
        val items = feed { if (it == "news.json") news else notes }.page(1).items
        assertEquals(
            listOf(
                NewsItem("news:n", "Frankenstein's Map", 1_797_552_000L, "https://launchercontent.mojang.com/v2/images/n.jpg", url = "https://www.minecraft.net/article/x", text = "26 maps"),
                NewsItem("release:26-4-1", "Minecraft: Java Edition 26.4.1", 1_797_518_200L, "https://launchercontent.mojang.com/v2/images/a.jpg", url = "https://www.minecraft.net/en-us/article/minecraft-java-edition-26-4-1", text = "No more rain! Happy mining!"),
            ),
            items,
        )
    }

    @Test
    fun `one file failing leaves the other, and both failing is a failure`() = runTest {
        assertEquals(listOf("release:26-4-1"), feed { if (it == "news.json") null else notes }.page(1).items.map { it.id })
        assertFailsWith<IllegalStateException> { feed { null }.page(1) }
    }

    @Test
    fun `only Mojang's launcher files are asked for, once a page, and there is no second page`() = runTest {
        val feed = feed { if (it == "news.json") news else notes }
        val _ = feed.page(1)
        assertTrue(feed.page(2).items.isEmpty())
        assertEquals(setOf("https://launchercontent.mojang.com/v2/javaPatchNotes.json", "https://launchercontent.mojang.com/v2/news.json"), asked.toSet())
        assertEquals(2, asked.size)
    }
}
