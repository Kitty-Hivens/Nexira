// The test plays the host: it puts the registries the console reads its keys from.
@file:OptIn(HostApi::class)

package dev.hivens.console.page

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import dev.hivens.console.api.ConsoleCommand
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.console.api.ConsoleSettings
import dev.hivens.console.api.ConsoleSnapshot
import dev.hivens.console.api.GameConsole
import dev.hivens.console.api.LogEntry
import dev.hivens.console.api.LogType
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.flowSource
import dev.hivens.services.HostApi
import dev.hivens.toolkit.compose.TestScene
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.junit.jupiter.api.Tag

/** The console as it runs, over a console that prints what it is told to. No language is provided, so a text is its key. */
@Tag("integration")
class ConsoleContentTest {

    private class Printing : GameConsole {
        override val snapshot = MutableStateFlow(ConsoleSnapshot())
        override val acceptsInput: StateFlow<Boolean> = MutableStateFlow(false)
        override val commands: StateFlow<List<ConsoleCommand>> = MutableStateFlow(emptyList())
        override val sessionStarts: StateFlow<Int> = MutableStateFlow(0)

        override fun print(text: String, type: LogType) {
            snapshot.value = ConsoleSnapshot(snapshot.value.entries + LogEntry(text, type, "12:00:00"))
        }

        override fun clear() = Unit
        override suspend fun loadHistoryBefore(count: Int): List<LogEntry> = emptyList()
        override fun submit(text: String): Boolean = false
        override fun addCommand(command: ConsoleCommand): AutoCloseable = AutoCloseable {}
        override fun export(entries: List<LogEntry>): String? = null
        override fun capturedSessions(packId: String): List<String> = emptyList()
        override fun readLog(path: String, limit: Int): List<LogEntry> = emptyList()
    }

    private val console = Printing()
    private var time = 0L

    private fun on(content: @Composable () -> Unit = { ConsoleContent(ConsoleSettings(), onSettingsChange = {}, gameConsole = console) }, body: TestScene.() -> Unit) {
        repeat(3) { console.print("line $it", LogType.INFO) }
        val sources = SourceRegistry().apply {
            register(ConsoleKeys.Console, flowSource(MutableStateFlow<GameConsole>(console)))
            register(ConsoleKeys.Settings, flowSource(MutableStateFlow(ConsoleSettings())))
        }
        TestScene(WIDTH, 400) {
            CompositionLocalProvider(LocalSourceRegistry provides sources, LocalCommandRegistry provides CommandRegistry(), content = content)
        }.use { scene ->
            scene.until("the lines are counted") { COUNT in scene.texts() }
            scene.body()
        }
    }

    private fun TestScene.frame() {
        time += 16_000_000L
        render(time).close()
    }

    /** Frames with time between them for the pass over the lines, which runs on another thread. */
    private fun TestScene.until(what: String, done: () -> Boolean) {
        repeat(200) {
            frame()
            if (done()) return
            Thread.sleep(10)
        }
        throw AssertionError("$what never happened, there is ${texts()}")
    }

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    private fun <T> TestScene.nodes(merged: Boolean = false, read: (List<SemanticsNode>) -> T): T =
        semantics { owners -> read(owners.flatMap { (if (merged) it.rootSemanticsNode else it.unmergedRootSemanticsNode).all() }) }

    private fun TestScene.texts(): List<String> =
        nodes { all -> all.flatMap { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } } }

    private fun TestScene.press(name: String) {
        val pressed = nodes { all ->
            val named = all.first { name in it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
            val click = generateSequence(named) { it.parent }.firstNotNullOf { it.config.getOrNull(SemanticsActions.OnClick)?.action }
            click()
        }
        assertTrue(pressed, "$name took no press")
    }

    @Test
    fun `the count of lines keeps its wording while a game prints`() = on {
        repeat(20) {
            console.print("one more", LogType.INFO)
            repeat(3) {
                frame()
                assertFalse(FILTERED in texts(), "nothing is filtered, and the head counts what is left")
            }
            Thread.sleep(5)
        }
    }

    @Test
    fun `a search closed by its cross filters nothing any more`() = on {
        press("consoleSearchPlaceholder")
        until("the search opened") { nodes { all -> all.any { SemanticsProperties.EditableText in it.config } } }
        val typed = nodes { all ->
            val set = all.firstNotNullOf { it.config.getOrNull(SemanticsActions.SetText)?.action }
            set(AnnotatedString("line 1"))
        }
        assertTrue(typed, "the field took no text")
        press("consoleSearchFilters")
        until("the log was filtered") { FILTERED in texts() }
        press("consoleSearchClose")
        until("the whole log came back") { COUNT in texts() }
    }

    @Test
    fun `in a window of its own nothing of the console touches the sides`() = on(content = { ConsoleScreenWidget() }) {
        val controls = nodes(merged = true) { all -> all.filter { SemanticsActions.OnClick in it.config }.map { it.boundsInRoot } }
        assertTrue(controls.size > 5, "the head is not drawn: $controls")
        assertEquals(emptyList(), controls.filter { it.left < 12f || it.right > WIDTH - 12f })
    }

    private companion object {
        const val WIDTH = 900
        const val COUNT = "consoleLines"
        const val FILTERED = "consoleLinesShown"
    }
}
