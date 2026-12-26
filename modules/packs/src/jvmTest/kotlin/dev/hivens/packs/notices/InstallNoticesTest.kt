package dev.hivens.packs.notices

import dev.hivens.launch.api.loader.LoaderRefused
import dev.hivens.packs.PackInstallService
import dev.hivens.packs.api.ArchiveFault
import dev.hivens.packs.api.PackArchiveRefused
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/** What is posted of an install, and what the notice of a failed one gives as the reason. */
@OptIn(ExperimentalCoroutinesApi::class)
class InstallNoticesTest {

    private fun bodyOf(language: String, failure: Exception): String? {
        val board = PostedNotices()
        runTest {
            val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
            val service = PackInstallService(runInstall = { _, _, _ -> error("not used") }, scope = scope)
            InstallNotices(service.installs, board, { packStrings(language) }, { if (it == "neoforge") "NeoForge" else it }).start(scope)
            val _ = service.run(key = "create:a", title = "Create") { _, _ -> throw failure }
            advanceUntilIdle()
            scope.cancel()
        }
        return board.posted.single().body
    }

    @Test
    fun `a loader this device cannot install is said in the language of the interface`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val expected = packStrings(language).text("notifInstallLoaderRefused", "NeoForge")
            assertTrue("NeoForge" in expected, language)
            assertEquals(expected, bodyOf(language, LoaderRefused("neoforge", "1.21.1")), language)
        }
    }

    @Test
    fun `a file that is no pack is said in the language of the interface`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val strings = packStrings(language)
            assertEquals(strings.text("notifInstallArchiveDamaged"), bodyOf(language, PackArchiveRefused(ArchiveFault.Damaged, "zip END header not found")))
            assertEquals(strings.text("notifInstallNotAPack"), bodyOf(language, PackArchiveRefused(ArchiveFault.NotAPack, "no index")))
        }
    }

    @Test
    fun `a failure nobody foresaw keeps its own message as the detail`() {
        assertEquals("connection reset", bodyOf("ru", IOException("connection reset")))
    }

    @Test
    fun `an install under way posts nothing, its end is posted once, and the same install run again is posted again`() = runTest {
        val board = PostedNotices()
        val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
        val service = PackInstallService(runInstall = { _, _, _ -> error("not used") }, scope = scope)
        InstallNotices(service.installs, board, { packStrings("en") }, { it }).start(scope)

        suspend fun endOfOne() {
            val key = service.run(key = "create:a", title = "Create") { _, progress -> progress(1, 2, "a.jar"); awaitCancellation() }
            advanceUntilIdle()
            val _ = service.run(key = "create:b", title = "Other") { _, _ -> awaitCancellation() }
            advanceUntilIdle()
            service.cancel(key)
            advanceUntilIdle()
            service.dismiss(key)
            advanceUntilIdle()
        }
        endOfOne()
        assertEquals(listOf("Create install cancelled"), board.posted.map { it.title })
        endOfOne()
        assertEquals(2, board.posted.size)
        scope.cancel()
    }
}
