package dev.hivens.console

import dev.hivens.i18n.api.Strings
import dev.hivens.launch.JoinObstacle
import dev.hivens.launch.LaunchError
import dev.hivens.launch.LauncherLogType
import dev.hivens.launch.LaunchLogEvent
import dev.hivens.i18n.api.Translator
import dev.hivens.launcher.platform.PlatformPaths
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
        PlatformPaths(dir),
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
        LaunchLogCollector(events, console, { it }) { Translator.KEYS.strings("nexira.console") }.start(scope)
        runBlocking { events.subscriptionCount.first { it > 0 } }
        events.tryEmit(LaunchLogEvent.Launching)
        assertEquals(listOf("console.launching"), lines(1))
    }

    @Test
    fun `a join a server will refuse is said by what stands in its way`() {
        LaunchLogCollector(events, console, { it }) { Translator.KEYS.strings("nexira.console") }.start(scope)
        runBlocking { events.subscriptionCount.first { it > 0 } }
        JoinObstacle.entries.forEach { events.tryEmit(LaunchLogEvent.JoinWillFail(it)) }
        assertEquals(listOf("console.join.switched.off", "console.join.not.prepared"), lines(2))
    }

    @Test
    fun `the launcher's own progress folds into one line`() {
        LaunchLogCollector(events, console, { it }) { Translator.KEYS.strings("nexira.console") }.start(scope)
        runBlocking { events.subscriptionCount.first { it > 0 } }
        events.tryEmit(LaunchLogEvent.ProcessOutput("Runtime 1/3", LauncherLogType.INFO))
        events.tryEmit(LaunchLogEvent.ProcessOutput("Runtime 2/3", LauncherLogType.INFO))
        events.tryEmit(LaunchLogEvent.ProcessOutput("[main/INFO]: Loading 5/100", LauncherLogType.INFO))
        assertEquals(listOf("Runtime 2/3", "[main/INFO]: Loading 5/100"), lines(2))
    }

    @Test
    fun `a game with no natives here names the loaders that help, and says so where there are none`() {
        val keys = Translator.KEYS.strings("nexira.console")
        val saying = object : Strings by keys {
            override fun text(key: String, vararg args: Any?): String = (listOf(key) + args).joinToString(" ")
        }
        LaunchLogCollector(events, console, { if (it == "unheard") "UnHeard Of" else it }) { saying }.start(scope)
        runBlocking { events.subscriptionCount.first { it > 0 } }
        events.tryEmit(LaunchLogEvent.Error(LaunchError.NoNatives(listOf("unheard", "other"))))
        events.tryEmit(LaunchLogEvent.Error(LaunchError.NoNatives()))
        assertEquals(listOf("console.no.natives UnHeard Of, other", "console.no.natives.no.loader"), lines(2))
    }
}
