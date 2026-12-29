package dev.hivens.home.page

import dev.hivens.news.api.NewsChannel
import dev.hivens.news.api.NewsItem
import kotlin.test.Test
import kotlin.test.assertEquals

class NewsBandTest {

    private fun channel(id: String, vararg entries: Pair<String, Long>) =
        NewsChannel(id, "test", id, items = entries.map { (title, date) -> NewsItem("$title@$date", title, date) })

    private fun titles(vararg channels: NewsChannel) = newsBand(channels.toList()).map { it.second.title }

    @Test
    fun `the channels are one band by date`() =
        assertEquals(listOf("c", "b", "a"), titles(channel("x", "a" to 1, "c" to 3), channel("y", "b" to 2)))

    @Test
    fun `what a channel says every month it says once, the last time`() =
        assertEquals(listOf("Vote results for November", "A new server"), titles(channel("x", "Vote results for October" to 5, "A new server" to 7, "Vote results for November" to 9)))

    @Test
    fun `versions of one thing are news each, and two channels do not silence each other`() {
        assertEquals(listOf("Game 26.4.1", "Game 26.4"), titles(channel("x", "Game 26.4" to 1, "Game 26.4.1" to 2)))
        assertEquals(2, titles(channel("x", "Vote results for May" to 1), channel("y", "Vote results for June" to 2)).size)
    }

    @Test
    fun `an entry without a date is not placed`() = assertEquals(listOf("a"), titles(channel("x", "a" to 1, "undated" to 0)))
}
