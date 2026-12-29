package dev.hivens.video.fetch.ytdlp

import dev.hivens.machine.Arch
import dev.hivens.machine.Platform
import dev.hivens.video.fetch.api.VideoFetch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class YtDlpTest {
    private val args = YtDlp.downloadArgs("yt-dlp", "/cache/ab.%(ext)s", "/cache/ab.info.json", listOf("399", "251"))

    @Test
    fun `an unfinished file never has the finished name`() {
        assertFalse("--no-part" in args)
    }

    @Test
    fun `it is told where to write, what to fetch and to say each step on a line`() {
        assertEquals("/cache/ab.%(ext)s", args[args.indexOf("-o") + 1])
        assertEquals("/cache/ab.info.json", args[args.indexOf("--load-info-json") + 1], "the page is not read again")
        assertEquals("399+251", args[args.indexOf("-f") + 1])
        assertTrue("--newline" in args)
        assertTrue(YtDlp.PROGRESS in args[args.indexOf("--progress-template") + 1])
    }

    @Test
    fun `a configuration of the person's own puts nothing in the place of the video, and is read`() {
        assertTrue("--no-write-thumbnail" in args)
        assertEquals("mp3>mp3", args[args.indexOf("--audio-format") + 1])
        for (all in listOf(args, YtDlp.pageArgs("yt-dlp", "https://example.com/a"))) assertFalse("--ignore-config" in all, "its cookies and its proxy are there")
    }

    @Test
    fun `a step is read with the size, the estimate of it, or neither`() {
        assertEquals(VideoFetch.Downloading(1_048_576, 4_194_304), YtDlp.progressIn("${YtDlp.PROGRESS} 1048576 4194304 4194304"))
        assertEquals(VideoFetch.Downloading(500_000, 2_000_000), YtDlp.progressIn("${YtDlp.PROGRESS} 500000 NA 2000000.5"))
        assertEquals(VideoFetch.Downloading(500_000, 0), YtDlp.progressIn("${YtDlp.PROGRESS} 500000 NA NA"))
    }

    @Test
    fun `a picture and a sound on their way one after the other are one video`() {
        val counted = YtDlp.Counted(total = 120)
        val steps = listOf(10L to 100L, 100L to 100L, 5L to 20L, 20L to 20L).map { (done, total) -> counted.of(VideoFetch.Downloading(done, total)) }
        assertEquals(listOf(10L, 100L, 105L, 120L), steps.map { it.doneBytes })
        assertEquals(listOf(120L), steps.map { it.totalBytes }.distinct())
        assertEquals(VideoFetch.Downloading(3, 9), YtDlp.Counted(total = 0).of(VideoFetch.Downloading(3, 9)), "a page may not tell the size")
    }

    @Test
    fun `any other line is no step`() {
        for (line in listOf("[youtube] Extracting URL: https://example.com", "", YtDlp.PROGRESS, "${YtDlp.PROGRESS} NA NA NA")) assertNull(YtDlp.progressIn(line), line)
    }

    @Test
    fun `each system has its build`() {
        assertEquals("yt-dlp.exe", YtDlp.releaseAsset(Platform.WINDOWS, Arch.ARM64))
        assertEquals("yt-dlp_macos", YtDlp.releaseAsset(Platform.MACOS, Arch.X64))
        assertEquals("yt-dlp_linux", YtDlp.releaseAsset(Platform.LINUX, Arch.X64))
        assertEquals("yt-dlp_linux_aarch64", YtDlp.releaseAsset(Platform.LINUX, Arch.ARM64))
        assertNull(YtDlp.releaseAsset(Platform.UNKNOWN, Arch.X64))
    }
}
