package dev.hivens.console.api

import kotlinx.coroutines.flow.StateFlow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The console: the lines the games and the launcher print, kept as a window of the latest and on disk for the rest,
 * what is typed into it, and the commands it answers itself. Every method may be called from any thread and returns at
 * once, but for [loadHistoryBefore].
 */
interface GameConsole {
    /** The window of lines kept in memory, published off the thread that prints, at most once per burst. */
    val snapshot: StateFlow<ConsoleSnapshot>

    /** Whether a running game takes what is typed. */
    val acceptsInput: StateFlow<Boolean>

    /** The commands the console answers itself, in the order they were added. */
    val commands: StateFlow<List<ConsoleCommand>>

    /** How many sessions started this run, which moves each time a game's output begins a session of its own. */
    val sessionStarts: StateFlow<Int>

    /** Prints [text] as a line of [type]. */
    fun print(text: String, type: LogType = LogType.INFO)

    /** Empties the window and ends the session's file. */
    fun clear()

    /**
     * Pages the [count] lines before the window back into it from the session's file, oldest first, and answers them.
     * Empty where there is nothing older.
     */
    suspend fun loadHistoryBefore(count: Int): List<LogEntry>

    /**
     * Takes a typed line: a command the console answers runs and the answer is true, anything else goes to the game
     * running, if one is. While a game takes the input it gets the bare line first, and a command is asked for with a
     * leading slash.
     */
    fun submit(text: String): Boolean

    /** Adds [command] to what the console answers, until the handle is closed. A key another command holds is taken over. */
    fun addCommand(command: ConsoleCommand): AutoCloseable

    /** Writes [entries] to a file of their own beside the session files and answers its path, null where it could not. */
    fun export(entries: List<LogEntry>): String?

    /** The paths of the sessions the console kept for the pack [packId], newest first. */
    fun capturedSessions(packId: String): List<String>

    /** The last [limit] lines of the log at [path], a session the console kept or a game's own, cleaned of what looks like a secret. */
    fun readLog(path: String, limit: Int = DEFAULT_READ_LIMIT): List<LogEntry>

    companion object {
        /** How many lines [readLog] reads at most where nothing else is asked. */
        const val DEFAULT_READ_LIMIT: Int = 5000
    }
}

/** The window of lines kept in memory. [historyOffset] is how many lines of the session's file come before it. */
data class ConsoleSnapshot(
    val entries: List<LogEntry> = emptyList(),
    val historyOffset: Int = 0,
)

/** What a line is. [DIVIDER] is one the console puts in itself, where a session begins. */
enum class LogType { INFO, ERROR, WARN, DIVIDER }

/** One line. [timestamp] is the time it was printed, `HH:mm:ss`. */
data class LogEntry(
    val text: String,
    val type: LogType,
    val timestamp: String = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date()),
    /** The colour and bold runs the line's ANSI escapes carried, over offsets into [text]. Empty for a plain line. */
    val colors: List<AnsiRun> = emptyList(),
)

/** A run of [LogEntry.text] from [start] to [end], exclusive, in [colorHex] (`#rrggbb`) where it has a colour, and bold or not. */
data class AnsiRun(
    val start: Int,
    val end: Int,
    val colorHex: String?,
    val bold: Boolean,
)

/** A line the console answers itself, by [name] and its [aliases]. */
data class ConsoleCommand(
    val name: String,
    val summary: String,
    val aliases: List<String> = emptyList(),
    /** Kept out of `help`. */
    val listed: Boolean = true,
    /**
     * Whether it may run off the thread that typed it. Reading the system or collecting goes off it, so the console
     * never blocks whatever draws it. False belongs to a command that touches what is drawn.
     */
    val offThread: Boolean = true,
    /** What it does, printing through the function it is handed. */
    val run: (print: (String, LogType) -> Unit) -> Unit,
) {
    /** Every spelling that reaches it, as the console looks a typed line up. */
    val keys: List<String> get() = (listOf(name) + aliases).map { it.trim().lowercase() }
}
