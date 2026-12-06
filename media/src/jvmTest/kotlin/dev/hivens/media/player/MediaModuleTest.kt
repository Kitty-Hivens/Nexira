package dev.hivens.media.player

import dev.hivens.widget.api.widgets
import dev.hivens.media.api.MediaApi
import dev.hivens.media.api.MediaWidgets
import dev.hivens.media.api.VideoShow
import dev.hivens.widget.model.WidgetKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class MediaModuleTest {

    @Test
    fun `the module provides the media API under its own id, in its API's package`() {
        assertEquals(MediaApi.ID, MediaModule.id)
        assertEquals(mapOf(MediaApi.ID to MediaApi.VERSION), MediaModule.provides)
        assertEquals(setOf("dev.hivens.media.api"), MediaModule.apiPackages.getValue(MediaApi.ID))
    }

    @Test
    fun `it brings the video in place, the window's video and the placed player`() {
        val kinds = MediaModule.widgets.all().keys
        assertTrue(MediaWidgets.Video in kinds)
        assertTrue(WidgetKind("media.fullscreen") in kinds)
        assertTrue(WidgetKind("home.new.video") in kinds)
    }

    @Test
    fun `a window shows one video at a time and closes it`() {
        val window = WindowVideo()
        window.show(VideoShow("https://example.com/a.mp4"))
        window.show(VideoShow("https://example.com/b.mp4", posterUrl = "https://example.com/b.png"))
        assertEquals(VideoShow("https://example.com/b.mp4", "https://example.com/b.png"), window.shown.value)
        window.close()
        assertNull(window.shown.value)
    }

    @Test
    fun `a controlled player and the window's video share one handoff per address`() {
        val handoffs = Handoffs()
        assertNull(handoffs.find("https://example.com/a.mp4"), "a video no player in place plays starts afresh")
        val placed = handoffs.of("https://example.com/a.mp4")
        assertSame(placed, handoffs.find("https://example.com/a.mp4"))
    }

    @Test
    fun `a size reads in the module's own units and the language's decimal mark`() {
        assertEquals("300 B", sizeOf(300L, mediaStrings("en")))
        assertEquals("1.5 GB", sizeOf(1_610_612_736L, mediaStrings("en")))
        assertEquals("1,5 ГБ", sizeOf(1_610_612_736L, mediaStrings("ru")))
    }
}
