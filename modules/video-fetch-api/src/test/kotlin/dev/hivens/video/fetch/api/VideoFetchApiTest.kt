package dev.hivens.video.fetch.api

import dev.hivens.module.ApiVersion
import java.nio.file.Paths
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class VideoFetchApiTest {

    @Test
    fun `the version module builds stamp is the version the API says it is`() {
        val stamped = requireNotNull(System.getProperty("nexira.videoFetchApi")) { "the build did not pass nexira.videoFetchApi" }
        assertEquals(VideoFetchApi.VERSION, ApiVersion.parse(stamped))
    }

    @Test
    fun `a file is told by its extension, whatever its case and what follows it`() {
        for (url in listOf("https://cdn.example.com/a.mp4", "https://cdn.example.com/A.WebM", "https://cdn.example.com/a.mkv?token=x.y", "https://cdn.example.com/a.ts#t=10")) {
            assertEquals(VideoAddress.File, videoAddress(url), url)
        }
    }

    @Test
    fun `a page is told by its host and its subdomains`() {
        for (url in listOf("https://www.youtube.com/watch?v=a", "https://youtu.be/a", "https://m.youtube.com/watch?v=a", "https://player.vimeo.com/video/1", "https://www.dailymotion.com/video/x1")) {
            assertEquals(VideoAddress.Page, videoAddress(url), url)
        }
    }

    @Test
    fun `anything else is no video`() {
        for (url in listOf("https://cdn.example.com/a.gif", "https://cdn.example.com/a.webp", "https://x/page?file=a.mp4", "https://notyoutube.com/watch", "https://example.com/youtube.com", "not a url", "")) {
            assertNull(videoAddress(url), url)
        }
    }

    @Test
    fun `only a finished file is taken for the video`() {
        val target = VideoTarget(Paths.get("cache"), "ab")
        for (leftover in listOf("ab.mp4.part", "ab.part", "ab.mp4.ytdl", "ab.ytdl", "ab.mp4.part-Frag3", "ab.mp4.part-Frag3.part", "ab.mp4.temp", "ab.temp.mp4", "ab.mp4.part.state")) {
            assertNull(target.finished(listOf(leftover)), leftover)
        }
        assertEquals("ab.mp4", target.finished(listOf("ab.mp4")))
        assertEquals("ab", target.finished(listOf("ab")), "an address with no extension keeps none")
    }

    @Test
    fun `neither a picture nor a sound beside the video is taken for it`() {
        val target = VideoTarget(Paths.get("cache"), "ab-1080")
        val beside = listOf("ab-1080.webp", "ab-1080.jpg", "ab-1080.m4a", "ab-1080.opus", "ab-1080.vtt", "ab-1080.url")
        assertNull(target.finished(beside))
        assertEquals("ab-1080.MKV", target.finished(beside + "ab-1080.MKV"))
    }

    @Test
    fun `a target finds its own finished file among the others`() {
        val target = VideoTarget(Paths.get("cache"), "ab")
        assertEquals("ab.webm", target.finished(listOf("cd.mp4", "ab.webm.part", "ab.webm")))
        assertNull(target.finished(listOf("abc.mp4", "ab.mp4.part")))
    }

    @Test
    fun `a step measures itself only where the size is known`() {
        assertEquals(0.25f, VideoFetch.Downloading(1, 4).fraction)
        assertEquals(1f, VideoFetch.Downloading(5, 4).fraction)
        assertNull(VideoFetch.Downloading(5, 0).fraction)
        assertNull(VideoFetch.ReadingPage.fraction)
    }
}
