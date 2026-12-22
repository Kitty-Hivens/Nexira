package dev.hivens.ui.notifications.drivers

import dev.hivens.launch.api.loader.LoaderRefused
import dev.hivens.launcher.ArchiveFault
import dev.hivens.launcher.PackArchiveRefused
import dev.hivens.launcher.PackInstallService
import dev.hivens.ui.i18n.NexiraStrings
import dev.hivens.ui.notifications.NotificationCenter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the notice of a failed install gives as the reason. */
@OptIn(ExperimentalCoroutinesApi::class)
class InstallDriverTest {

    private fun bodyOf(language: String, failure: Exception): String? {
        var body: String? = null
        runTest {
            val scope = CoroutineScope(StandardTestDispatcher(testScheduler))
            val center = NotificationCenter()
            val service = PackInstallService(runInstall = { _, _, _, _ -> error("not used") }, scope = scope)
            InstallDriver(service, center, scope) { NexiraStrings.shipped(language) }.start()
            service.run(key = "create:a", title = "Create") { _, _ -> throw failure }
            advanceUntilIdle()
            body = center.groups.value.single().latest.body
            scope.cancel()
        }
        return body
    }

    @Test
    fun `a loader this device cannot install is said in the language of the interface`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val expected = NexiraStrings.shipped(language).text("notifInstallLoaderRefused", "NeoForge")
            assertEquals(expected, bodyOf(language, LoaderRefused("neoforge", "1.21.1")), language)
        }
    }

    @Test
    fun `a file that is no pack is said in the language of the interface`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val words = NexiraStrings.shipped(language)
            assertEquals(words.text("notifInstallArchiveDamaged"), bodyOf(language, PackArchiveRefused(ArchiveFault.Damaged, "zip END header not found")))
            assertEquals(words.text("notifInstallNotAPack"), bodyOf(language, PackArchiveRefused(ArchiveFault.NotAPack, "no index")))
        }
    }

    @Test
    fun `a failure nobody foresaw keeps its own message as the detail`() {
        assertEquals("connection reset", bodyOf("ru", IOException("connection reset")))
    }
}
