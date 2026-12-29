package dev.hivens.notices

import dev.hivens.notices.api.Severity
import dev.hivens.notices.api.Kind
import dev.hivens.notices.api.NotifGlyph
import dev.hivens.notices.api.PersistedNotification
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NoticeHistoryTest {

    private lateinit var dir: Path

    /** A history over [file], whose writes run at once. */
    private fun history(file: Path, cap: Int = NoticeHistory.DEFAULT_CAP) = NoticeHistory(file, cap) { content -> Files.writeString(file, content()) }

    @BeforeTest
    fun setUp() {
        dir = Files.createTempDirectory("nexira-archive-test-")
    }

    @AfterTest
    fun tearDown() {
        val _ = runCatching { dir.toFile().deleteRecursively() }
    }

    private fun entry(
        kind: Kind,
        title: String,
        sourceKey: String = "pack:Create",
        severity: Severity = Severity.Info,
    ) = PersistedNotification(
        sourceKey = sourceKey,
        sender = "Create",
        iconUrl = null,
        severity = severity,
        kind = kind,
        title = title,
        body = null,
        createdAtEpoch = 0L,
    )

    @Test
    fun `a non-progress record persists and reloads across instances`() {
        val file = dir.resolve("n.json")
        val store = history(file)
        store.record(entry(Kind.OneShot, "Done"))

        val reloaded = history(file)
        assertEquals(listOf("Done"), reloaded.log.value.map { it.title }, "archive survives a fresh instance")
    }

    @Test
    fun `consecutive progress for one source coalesces in place`() {
        val store = history(dir.resolve("n.json"))
        repeat(10) { i -> store.record(entry(Kind.Progress, "p$i")) }

        assertEquals(1, store.log.value.size, "a run of progress ticks is one entry")
        assertEquals("p9", store.log.value.single().title, "latest tick wins")
    }

    @Test
    fun `a progress run then a terminal keeps both`() {
        val store = history(dir.resolve("n.json"))
        repeat(5) { store.record(entry(Kind.Progress, "tick")) }
        store.record(entry(Kind.OneShot, "done"))

        assertEquals(listOf("done", "tick"), store.log.value.map { it.title })
    }

    @Test
    fun `archive is capped, newest first`() {
        val store = history(dir.resolve("n.json"), cap = 3)
        repeat(5) { i -> store.record(entry(Kind.OneShot, "e$i", sourceKey = "k$i")) }

        assertEquals(3, store.log.value.size)
        assertEquals("e4", store.log.value.first().title, "oldest dropped at the cap")
    }

    @Test
    fun `glyph survives the persistence round-trip`() {
        val file = dir.resolve("n.json")
        val store = history(file)
        store.record(entry(Kind.OneShot, "Update available").copy(glyph = NotifGlyph.Update))

        val reloaded = history(file)
        assertEquals(
            NotifGlyph.Update,
            reloaded.log.value.single().glyph,
            "the glyph projection round-trips through the archive file",
        )
    }

    @Test
    fun `clear empties memory and disk`() {
        val file = dir.resolve("n.json")
        val store = history(file)
        store.record(entry(Kind.OneShot, "Done"))

        store.clear()

        assertTrue(store.log.value.isEmpty())
        assertTrue(history(file).log.value.isEmpty(), "cleared state persisted")
    }

    @Test
    fun `writes that wait are each the history as it stands, so an older one cannot undo a newer`() {
        val file = dir.resolve("n.json")
        val waiting = ArrayList<() -> String>()
        val kept = NoticeHistory(file) { content -> waiting += content }
        kept.record(entry(Kind.OneShot, "first"))
        kept.clear()
        val oldest = waiting[0]
        Files.writeString(file, oldest())
        assertTrue(history(file).log.value.isEmpty())
    }

    @Test
    fun `a history that cannot be read starts empty, and with no file it lasts for the run`() {
        val file = dir.resolve("n.json")
        Files.writeString(file, "{ damaged")
        assertTrue(history(file).log.value.isEmpty())
        val unkept = NoticeHistory(null) {}
        unkept.record(entry(Kind.OneShot, "said"))
        assertEquals(listOf("said"), unkept.log.value.map { it.title })
    }
}
