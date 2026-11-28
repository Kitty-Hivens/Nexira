package hivens.ui.logic

import hivens.core.data.LauncherLogType
import hivens.core.launch.LaunchLogEvent
import hivens.i18n.api.Translator
import hivens.launcher.platform.PlatformPaths
import hivens.ui.utils.GameConsoleService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The console's lines as the process writes them from the launches, with nothing of the interface drawn. */
class LaunchLogCollectorTest {

    private val dir = Files.createTempDirectory("launch-log-")
    private val console = GameConsoleService(
        PlatformPaths(osName = "linux", home = dir, bootstrapDataDir = { null }, env = { if (it == "NEXIRA_DATA_DIR") dir.toString() else null }),
    )
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val events = MutableSharedFlow<LaunchLogEvent>(extraBufferCapacity = 16)

    @AfterTest
    fun tearDown() {
        scope.cancel()
        runBlocking { console.close() }
        dir.toFile().deleteRecursively()
    }

    private fun lines(count: Int): List<String> = runBlocking {
        withTimeout(5_000) { console.snapshot.first { it.entries.size >= count } }.entries.map { it.text }
    }

    @Test
    fun `a launch is written to the console in the words in use, with no interface drawn`() {
        LaunchLogCollector(events, console) { Translator.KEYS.strings("nexira") }.start(scope)
        runBlocking { events.subscriptionCount.first { it > 0 } }
        events.tryEmit(LaunchLogEvent.Launching)
        assertEquals(listOf("stateLaunching"), lines(1))
    }

    @Test
    fun `the launcher's own progress folds into one line`() {
        LaunchLogCollector(events, console) { Translator.KEYS.strings("nexira") }.start(scope)
        runBlocking { events.subscriptionCount.first { it > 0 } }
        events.tryEmit(LaunchLogEvent.ProcessOutput("Runtime 1/3", LauncherLogType.INFO))
        events.tryEmit(LaunchLogEvent.ProcessOutput("Runtime 2/3", LauncherLogType.INFO))
        events.tryEmit(LaunchLogEvent.ProcessOutput("[main/INFO]: Loading 5/100", LauncherLogType.INFO))
        assertEquals(listOf("Runtime 2/3", "[main/INFO]: Loading 5/100"), lines(2))
    }
}
