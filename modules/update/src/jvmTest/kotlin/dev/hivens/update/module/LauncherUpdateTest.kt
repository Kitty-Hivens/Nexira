package dev.hivens.update.module

import dev.hivens.http.HttpClientProvider
import dev.hivens.transfer.TransferEngine
import dev.hivens.i18n.api.Translator
import dev.hivens.update.api.LauncherOrigin
import dev.hivens.update.api.LauncherUpdateSettings
import dev.hivens.update.api.UpdateApi
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.sets.SetStore
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** The update as the module keeps it: nothing asked where it says why not, and no restart before a set is ready. */
class LauncherUpdateTest {

    private val dir: Path = createTempDirectory("launcher-update")
    private val scope = CoroutineScope(SupervisorJob())
    private var restarted = false

    @AfterTest
    fun cleanUp() {
        scope.cancel()
        val _ = dir.toFile().deleteRecursively()
    }

    private fun update(withoutUpdates: String?, text: suspend (String) -> String = { "[]" }) = LauncherUpdate(
        store = SetStore(dir.resolve(SetStore.DIR)),
        transfers = TransferEngine(HttpClientProvider { HttpClient(MockEngine { respond("nothing is fetched") }) }),
        running = "2.5.0",
        platform = "linux-x64",
        withoutUpdates = withoutUpdates,
        settings = { LauncherUpdateSettings() },
        languages = { listOf("en") },
        strings = { Translator.KEYS.strings(UpdateApi.ID) },
        scope = scope,
        network = { },
        text = text,
    )

    @Test
    fun `a launcher that takes no update says why and asks nothing`() {
        var asked = false
        val update = update("this launcher was built from source") { asked = true; "[]" }

        assertEquals(UpdatePhase.Unavailable("this launcher was built from source"), update.state.value.phase)
        assertEquals("2.5.0", update.state.value.running)
        update.check()
        update.fetch()
        update.restart { restarted = true }
        assertFalse(restarted, "nothing is ready to start")
        assertFalse(asked, "nothing is asked")
    }

    @Test
    fun `a restart asked for before a set is ready starts nothing`() {
        update(null).restart { restarted = true }

        assertFalse(restarted)
    }

    @Test
    fun `where the launcher came from names its file and not its folder`() {
        assertEquals(LauncherOrigin("2.5.1-88fc1ef7d0ab", "Nexira.AppImage"), originOf("2.5.1-88fc1ef7d0ab", "/home/someone/Apps/Nexira.AppImage"))
        assertEquals(LauncherOrigin(null, "Nexira.exe"), originOf(null, "C:\\Users\\someone\\Nexira.exe"))
        assertEquals(LauncherOrigin(), originOf("", null))
    }

    @Test
    fun `a build from source, a dev build and a release say whether they take updates`() {
        assertEquals("this launcher was built from source", withoutUpdates("2.5.0-3-gabc1234"))
        assertEquals("this launcher was built from source", withoutUpdates("0.0.0-dev"))
        assertNull(withoutUpdates("2.5.0"), "a desktop release takes its own update")
    }
}
