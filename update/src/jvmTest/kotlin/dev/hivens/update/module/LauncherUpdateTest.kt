package dev.hivens.update.module

import dev.hivens.core.api.HttpClientProvider
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.data.SettingsData
import dev.hivens.core.net.TransferEngine
import dev.hivens.core.update.release.SetStore
import dev.hivens.test.buildMockClient
import dev.hivens.update.api.UpdatePhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** The update as the module keeps it: nothing asked where the host says why not, and no restart before a set is ready. */
class LauncherUpdateTest {

    private val dir: Path = createTempDirectory("launcher-update")
    private val scope = CoroutineScope(SupervisorJob())

    @AfterTest
    fun cleanUp() {
        scope.cancel()
        val _ = dir.toFile().deleteRecursively()
    }

    private class Settings : ISettingsService {
        override fun getSettings(): SettingsData = SettingsData()
        override fun saveSettings(settings: SettingsData) = Unit
    }

    private class Host(override val withoutUpdates: String?, dir: Path, http: HttpClientProvider) : UpdateHost {
        var restarted = false
        override val running = "2.5.0"
        override val platform = "linux-x64"
        override val store = SetStore(dir.resolve("app"))
        override val transfers = TransferEngine(http)
        override val http = http
        override val network = NetworkWatch { }
        override fun restart() {
            restarted = true
        }
    }

    @Test
    fun `a launcher that takes no update says why and asks nothing`() {
        val http = buildMockClient(body = "nothing is asked")
        val host = Host("this launcher was built from source", dir, http)

        val update = LauncherUpdate(host, Settings(), { listOf("en") }, scope)

        assertEquals(UpdatePhase.Unavailable("this launcher was built from source"), update.state.value.phase)
        assertEquals("2.5.0", update.state.value.running)
        update.check()
        update.fetch()
        update.restart()
        assertFalse(host.restarted, "nothing is ready to start")
    }

    @Test
    fun `a restart asked for before a set is ready starts nothing`() {
        val host = Host(null, dir, buildMockClient(body = "[]"))
        val update = LauncherUpdate(host, Settings(), { listOf("en") }, scope)

        update.restart()

        assertFalse(host.restarted)
    }
}
