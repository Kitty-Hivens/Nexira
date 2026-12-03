package dev.hivens.ui.console

import dev.hivens.console.api.ConsoleCommand
import dev.hivens.console.api.ConsoleSnapshot
import dev.hivens.console.api.GameConsole
import dev.hivens.console.api.LogEntry
import dev.hivens.console.api.LogType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** A console that keeps what it is told in memory, for the host's tests that need one and not the console module's. */
internal class FakeConsole : GameConsole {
    val printed = mutableListOf<Pair<String, LogType>>()
    private val added = MutableStateFlow<List<ConsoleCommand>>(emptyList())

    override val snapshot: StateFlow<ConsoleSnapshot> = MutableStateFlow(ConsoleSnapshot())
    override val acceptsInput: StateFlow<Boolean> = MutableStateFlow(false)
    override val commands: StateFlow<List<ConsoleCommand>> = added
    override val sessionStarts: StateFlow<Int> = MutableStateFlow(0)

    override fun print(text: String, type: LogType) {
        printed += text to type
    }

    override fun clear() = Unit

    override suspend fun loadHistoryBefore(count: Int): List<LogEntry> = emptyList()

    override fun submit(text: String): Boolean = false

    override fun addCommand(command: ConsoleCommand): AutoCloseable {
        added.value += command
        return AutoCloseable { added.value -= command }
    }

    override fun export(entries: List<LogEntry>): String? = null

    override fun capturedSessions(packId: String): List<String> = emptyList()

    override fun readLog(path: String, limit: Int): List<LogEntry> = emptyList()
}
