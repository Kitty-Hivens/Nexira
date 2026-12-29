package dev.hivens.video.fetch.ytdlp

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class PageTest {
    /** The page of a video in 4K, cut to a few of its files: the order, the ids and what is null are as they came. */
    private val page = Page.of(
        """
        {"title": "Big Buck Bunny", "artist": null, "channel": "Blender", "uploader": "somebody", "thumbnail": "https://example.com/a.jpg", "formats": [
        {"format_id": "sb0", "vcodec": "none", "acodec": "none", "width": 320, "height": 180, "protocol": "mhtml"},
        {"format_id": "234", "vcodec": "none", "acodec": null, "audio_channels": null, "protocol": "m3u8_native"},
        {"format_id": "140", "vcodec": "none", "acodec": "mp4a.40.2", "audio_channels": 2, "protocol": "https", "filesize": 10271496},
        {"format_id": "251", "vcodec": "none", "acodec": "opus", "audio_channels": 2, "protocol": "https", "filesize": 10206682},
        {"format_id": "258", "vcodec": "none", "acodec": "mp4a.40.2", "audio_channels": 6, "protocol": "https", "filesize": 30767611},
        {"format_id": "773", "vcodec": null, "acodec": null, "width": null, "height": null, "protocol": "https"},
        {"format_id": "18", "vcodec": "avc1.42001E", "acodec": "mp4a.40.2", "width": 640, "height": 360, "audio_channels": 2, "protocol": "https", "filesize_approx": 30076497},
        {"format_id": "135", "vcodec": "avc1.4D401F", "acodec": "none", "width": 854, "height": 480, "protocol": "https"},
        {"format_id": "399", "vcodec": "av01.0.09M.08", "acodec": "none", "width": 1920, "height": 1080, "protocol": "https", "filesize": 135906768},
        {"format_id": "617", "vcodec": "vp09.00.41.08", "acodec": "none", "width": 1920, "height": 1080, "protocol": "m3u8_native"},
        {"format_id": "401", "vcodec": "av01.0.13M.08", "acodec": "none", "width": 3840, "height": 2160, "protocol": "https", "filesize": 701544095}]}
        """.replace("\n", " "),
    )

    private fun ids(quality: Int?, joins: Boolean = true) = page.choose(quality, joins).map { it.id }

    @Test
    fun `it is called as it is, by its channel where nobody is named`() {
        assertEquals(listOf("Big Buck Bunny", "Blender", "https://example.com/a.jpg"), listOf(page.title, page.by, page.pictureUrl))
    }

    @Test
    fun `every quality is offered where a picture and a sound can be joined, and only the whole file where not`() {
        assertEquals(listOf(2160, 1080, 480, 360), page.qualities(joins = true))
        assertEquals(listOf(360), page.qualities(joins = false))
    }

    @Test
    fun `a picture comes with the best sound in two channels, and a whole file by itself`() {
        assertEquals(listOf("399", "251"), ids(1080), "a file before the pieces that stand after it")
        assertEquals(listOf("401", "251"), ids(2160))
        assertEquals(listOf("18"), ids(360))
        assertEquals(listOf("18"), ids(1080, joins = false))
        assertEquals(146_113_450L, page.choose(1080, joins = true).sumOf { it.bytes ?: 0L })
    }

    @Test
    fun `one that is not there gives way to the nearest`() {
        assertEquals(listOf("399", "251"), ids(1440))
        assertEquals(listOf("18"), ids(144))
        assertEquals(emptyList(), ids(null))
        assertEquals(emptyList(), Page.of("""{"title": "A"}""").choose(1080, joins = true))
        assertNull(Page.of("{}").title)
    }

    @Test
    fun `a page is remembered for an hour, and the last few of them`() {
        var now = 0L
        val pages = Pages { now }
        pages.keep("a", page)
        assertSame(page, pages.of("a"))
        now += 3_599L * 1_000_000_000L
        assertSame(page, pages.of("a"))
        now += 1_000_000_000L
        assertNull(pages.of("a"))
        for (url in listOf("a", "b", "c", "d", "e")) pages.keep(url, page)
        assertNull(pages.of("a"))
        pages.forget("e")
        assertEquals(listOf("b", "c", "d"), listOf("a", "b", "c", "d", "e").filter { pages.of(it) != null })
    }

    @Test
    fun `a quality is called what video services call it`() {
        val named = mapOf((1920 to 1080) to 1080, (1080 to 1920) to 1080, (1920 to 804) to 1080, (2560 to 1072) to 1440, (854 to 480) to 480, (426 to 240) to 240, (960 to 720) to 720, (256 to 144) to 144)
        for ((size, quality) in named) assertEquals(quality, Page.qualityOf(size.first, size.second), "$size")
    }
}
