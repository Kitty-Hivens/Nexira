package dev.hivens.console

import dev.hivens.console.api.ConsoleCommand
import dev.hivens.console.api.ConsoleSnapshot
import dev.hivens.console.api.GameConsole
import dev.hivens.console.api.LogEntry
import dev.hivens.console.api.LogType
import dev.hivens.core.logging.Redactor
import dev.hivens.launcher.platform.PlatformPaths
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.LoggerFactory
import java.io.BufferedWriter
import java.io.File
import java.io.FileWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.time.Duration.Companion.milliseconds

private val log = LoggerFactory.getLogger("GameConsoleService")

/**
 * Holds the live console buffer + mirrors each entry to a per-session
 * `game-output-*.log` file. FULLY DECOUPLED from the UI thread:
 *
 * A modded Minecraft start floods stdout (5000+ lines in ~2s). The old design
 * mutated a `mutableStateListOf` AND `flush()`ed the file PER LINE on whatever
 * thread called [append] -- which is Main (the launcher event collector runs in
 * a LaunchedEffect). That dead-hung the UI during load and sometimes crashed
 * the shell. Now every mutating call is a non-blocking enqueue onto [channel];
 * a single drainer coroutine on [Dispatchers.IO] owns ALL mutable buffer + file
 * state (so no locks), batches file writes (one flush per drained burst, never
 * per line), and publishes a coalesced immutable [ConsoleSnapshot] at most once
 * per burst. The UI only ever observes that snapshot.
 *
 * The in-memory buffer is a sliding window: only the latest [maxLines] entries
 * are kept; older entries drop off the front but remain on disk and page back
 * via [loadHistoryBefore].
 *
 * Whether the console is on screen is not this: it is the host's, a composition
 * of the document open in a window of its own.
 *
 * Constructor-injected [paths] (not a static `PlatformPaths.system()`) so the
 * console honors a mid-session data-dir migration. One for the app, made by the
 * console module; everything it publishes is a StateFlow, so whatever draws it
 * reads it the way it reads any other value.
 */
class GameConsoleService(
    private val paths: PlatformPaths,
) : GameConsole {
    private val _snapshot = MutableStateFlow(ConsoleSnapshot())

    /** Coalesced, off-thread view of the buffer. */
    override val snapshot: StateFlow<ConsoleSnapshot> = _snapshot.asStateFlow()

    /**
     * Command sink: set when a game process spawns, cleared on error or a clean
     * exit (see [followLaunches]). Null while no game runs.
     */
    @Volatile
    private var commandSink: ((String) -> Unit)? = null

    private val accepting = MutableStateFlow(false)
    override val acceptsInput: StateFlow<Boolean> = accepting.asStateFlow()

    /** The commands the console answers itself, matched before a typed line is forwarded to the game. */
    private val local = MutableStateFlow<List<ConsoleCommand>>(emptyList())
    override val commands: StateFlow<List<ConsoleCommand>> = local.asStateFlow()

    /** Whether the module started it: the built-in commands, the launches it writes and the limit it follows. Once. */
    internal val started = AtomicBoolean(false)

    /** Where a command that may leave the typing thread runs. */
    private val commandScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /**
     * In-memory sliding-window cap. `ConsoleSettings.maxInMemoryLines` drives
     * this at runtime; read by the drainer thread on every trim, written from
     * the UI thread -- @Volatile for cross-thread visibility (a late-applied
     * change is harmless).
     */
    @Volatile
    var maxLines: Int = 5000

    /**
     * Monotonic session-start counter, bumped on every [startSession] (on the
     * caller thread, before the drainer opens the file) so a list of a pack's
     * sessions can re-list as one begins.
     */
    private val starts = MutableStateFlow(0)
    override val sessionStarts: StateFlow<Int> = starts.asStateFlow()

    // ── Drainer-owned state (touched ONLY on the drainer coroutine) ──────────
    private val buffer = ArrayDeque<LogEntry>()
    private val slotEntries = HashMap<String, LogEntry>()
    private var historyOffset = 0
    private var sessionFile: File? = null
    private var sessionWriter: BufferedWriter? = null
    private val fileDateFmt = SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.ROOT)

    // Unlimited so the cheap producer (trySend on Main) never blocks or drops;
    // a flood backs up in the channel and the drainer batch-empties it.
    private val channel = Channel<Msg>(Channel.UNLIMITED)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        scope.launch { drainLoop() }
    }

    private sealed interface Msg {
        data class Append(val text: String, val type: LogType) : Msg
        data class AppendOrUpdate(val slotId: String, val text: String, val type: LogType) : Msg
        data class StartSession(val packId: String?, val packLabel: String?) : Msg
        data object Clear : Msg
        data class LoadHistory(val count: Int, val result: CompletableDeferred<List<LogEntry>>) : Msg
        data class Close(val done: CompletableDeferred<Unit>) : Msg
    }

    /**
     * Drain loop: block for one message, then batch-drain everything else queued
     * without suspending. Under a flood this collapses thousands of appends into
     * one flush + one snapshot publish; when idle it is one publish per line.
     */
    private suspend fun drainLoop() {
        for (first in channel) {
            applySafely(first)
            while (true) {
                val next = channel.tryReceive().getOrNull() ?: break
                applySafely(next)
            }
            flushWriter()
            publish()
        }
    }

    /**
     * [apply], with a failure confined to the one message. The loop is the only
     * consumer of an unbounded channel, so a throw that ended it ended the console
     * for the life of the process: producers went on enqueueing, the window went on
     * showing the last snapshot, and a scroll-up waited for an answer nobody would
     * send. A message someone is waiting on is answered anyway.
     */
    private fun applySafely(msg: Msg) {
        try {
            apply(msg)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Console message {} failed, the console carries on", msg::class.simpleName, e)
            when (msg) {
                is Msg.LoadHistory -> msg.result.complete(emptyList())
                is Msg.Close -> msg.done.complete(Unit)
                else -> Unit
            }
        }
    }

    /**
     * Turns a raw game line into an entry: ANSI escapes become colour runs, the
     * stripped text is redacted, and the runs are kept only when redaction did
     * not move offsets (it rarely fires, so coloured lines stay coloured).
     */
    private fun entryOf(text: String, type: LogType): LogEntry {
        val parsed = parseAnsi(text)
        val redacted = Redactor.redact(parsed.text)
        val colors = if (redacted == parsed.text) parsed.runs else emptyList()
        return LogEntry(redacted, type, colors = colors)
    }

    private fun apply(msg: Msg) {
        when (msg) {
            is Msg.Append -> {
                val entry = entryOf(msg.text, msg.type)
                buffer.addLast(entry)
                trim()
                writeLine(entry)
            }
            is Msg.AppendOrUpdate -> {
                // TTY carriage-return semantics: overwrite the slot's line in
                // place so a flood of "Runtime 1/1342 ... 1342/1342" collapses
                // to one updating line. NOT mirrored to the file (launcher-
                // internal provisioning ticks; archiving every tick would bloat
                // the file and break the disk/line-index alignment).
                val entry = entryOf(msg.text, msg.type)
                val prev = slotEntries[msg.slotId]
                // From the tail: a slot's line is the one being updated right now,
                // so it sits at or near the end. Scanning from the front cost a
                // walk of the whole window per tick, and a provisioning run is
                // thousands of ticks.
                //
                // By identity, as forgetSlot below matches: an entry is a data class,
                // and an equal line elsewhere in the window, an ordinary line that
                // reads the same, would be the one replaced.
                val idx = if (prev != null) lastIndexOfSame(prev) else -1
                if (idx >= 0) {
                    buffer[idx] = entry
                } else {
                    buffer.addLast(entry)
                    trim()
                }
                slotEntries[msg.slotId] = entry
            }
            is Msg.StartSession -> openSession(msg.packId, msg.packLabel)
            is Msg.Clear -> {
                buffer.clear()
                slotEntries.clear()
                closeWriter()
                historyOffset = 0
            }
            is Msg.LoadHistory -> msg.result.complete(pageHistory(msg.count))
            is Msg.Close -> {
                closeWriter()
                msg.done.complete(Unit)
            }
        }
    }

    private fun trim() {
        while (buffer.size > maxLines) {
            val aged = buffer.removeFirst()
            // historyOffset is read as a FILE LINE index when the window pages
            // history back, and a slot line is never mirrored to the file. Counting
            // one as it ages out sends every later page-in that many lines deeper
            // into the file than the window actually begins.
            if (!forgetSlot(aged)) historyOffset += 1
        }
    }

    /** The last position holding [entry] itself, not an equal one; -1 when none does. */
    private fun lastIndexOfSame(entry: LogEntry): Int {
        val it = buffer.listIterator(buffer.size)
        while (it.hasPrevious()) {
            if (it.previous() === entry) return it.nextIndex()
        }
        return -1
    }

    /**
     * Drops [aged] from the slot map when it is a slot's current line; true when it
     * was. By identity, not equality: two ticks can carry the same text.
     */
    private fun forgetSlot(aged: LogEntry): Boolean {
        val entries = slotEntries.entries.iterator()
        while (entries.hasNext()) {
            if (entries.next().value === aged) {
                entries.remove()
                return true
            }
        }
        return false
    }

    private fun publish() {
        _snapshot.value = ConsoleSnapshot(buffer.toList(), historyOffset)
    }

    // ── Public enqueue surface (non-blocking, callable from any thread) ──────

    override fun print(text: String, type: LogType) {
        channel.trySend(Msg.Append(text, type))
    }

    fun appendOrUpdate(slotId: String, text: String, type: LogType = LogType.INFO) {
        channel.trySend(Msg.AppendOrUpdate(slotId, text, type))
    }

    /**
     * Open a new session. [packId] names the file, [packLabel] names the pack in
     * the divider -- the launch event carries both, and the console used to print
     * neither, so a console showing two sessions could not say which pack either
     * one was.
     */
    fun startSession(packId: String? = null, packLabel: String? = null) {
        // Bumped on the caller thread, before the drainer opens the file, so a
        // reader that lists the files on the bump finds the new one soon after.
        starts.update { it + 1 }
        channel.trySend(Msg.StartSession(packId, packLabel))
    }

    override fun clear() {
        channel.trySend(Msg.Clear)
    }

    /**
     * Page the [count] entries immediately before the sliding-window start back
     * into the live buffer (scroll-up). Routed through the drainer so the buffer
     * + historyOffset stay single-owner; returns the loaded entries (oldest
     * first) for the caller's scroll-anchor math. Empty when there is no
     * remaining history / no session file / read failure.
     */
    override suspend fun loadHistoryBefore(count: Int): List<LogEntry> {
        if (count <= 0) return emptyList()
        val result = CompletableDeferred<List<LogEntry>>()
        if (!channel.trySend(Msg.LoadHistory(count, result)).isSuccess) return emptyList()
        // Bounded like [close], and for the same reason: with nothing draining, an
        // unbounded wait suspended the scroll that asked for ever.
        return withTimeoutOrNull(HISTORY_ACK_TIMEOUT_MS.milliseconds) { result.await() } ?: emptyList()
    }

    /**
     * Stop the drainer and let go of the session file. Routed through the channel
     * so the writer is closed by its owner thread, after every already-queued line
     * has been mirrored.
     *
     * The service lives as long as the process, so nothing in the shell
     * calls this; it exists for callers that must release the handle while the
     * process keeps running -- a test tearing down its temp dir, or a data-dir
     * migration. Windows refuses to delete or move a file that is still open.
     * Idempotent: a second call finds the channel closed and returns.
     */
    suspend fun close() {
        val done = CompletableDeferred<Unit>()
        val queued = channel.trySend(Msg.Close(done)).isSuccess
        // Bounded on purpose. The drainer owns the writer, so the handshake is
        // what keeps queued lines ordered ahead of the close -- but a drainer
        // that died on an unexpected throw would otherwise strand the caller
        // forever, and a console mirror is never worth hanging a shutdown over.
        val acked = queued && withTimeoutOrNull(CLOSE_ACK_TIMEOUT_MS.milliseconds) { done.await() } != null
        channel.close()
        scope.cancel()
        commandScope.cancel()
        if (queued && !acked) {
            // Nothing is draining any more, so there is no writer to race with.
            log.warn("Console drainer did not acknowledge close; releasing the session file directly")
            closeWriter()
        }
    }

    // ── Drainer-thread implementation ────────────────────────────────────────

    private fun openSession(packId: String?, packLabel: String?) {
        slotEntries.clear()
        closeWriter()
        historyOffset = 0
        try {
            val stamp = fileDateFmt.format(Date())
            val fileName = if (packId.isNullOrBlank()) {
                "game-output-$stamp.log"
            } else {
                "game-output-${sanitizeId(packId)}-$stamp.log"
            }
            val file = File(logsDir(), fileName)
            sessionFile = file
            sessionWriter = BufferedWriter(FileWriter(file, true))
        } catch (e: Exception) {
            log.warn("Could not open per-session game-output log; in-memory console still works", e)
        }
        // Session-start divider goes into BOTH buffer and file so a history
        // reload reconstructs the marker on the same line index as the live view.
        val time = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date())
        val named = packLabel?.takeIf { it.isNotBlank() }?.let { " -- $it" }.orEmpty()
        val entry = LogEntry("--------- Session started $time$named ---------", LogType.DIVIDER, time)
        buffer.addLast(entry)
        writeLine(entry)
    }

    /** Read+prepend history; returns the loaded entries (oldest first). */
    private fun pageHistory(count: Int): List<LogEntry> {
        val current = historyOffset
        if (current <= 0) return emptyList()
        sessionWriter?.flush()
        val file = sessionFile ?: return emptyList()
        if (!file.exists()) return emptyList()

        val take = count.coerceAtMost(current)
        val skip = current - take
        val out = ArrayList<LogEntry>(take)
        try {
            file.bufferedReader().use { reader ->
                // Disk file index = entry index since startSession, so
                // historyOffset N means file lines [0..N) are the dropped tail.
                var skipped = 0
                while (skipped < skip) {
                    if (reader.readLine() == null) break
                    skipped++
                }
                var taken = 0
                while (taken < take) {
                    val raw = reader.readLine() ?: break
                    out.add(parseFileLine(raw))
                    taken++
                }
            }
        } catch (e: Exception) {
            log.warn("Failed to load history for sliding window", e)
            return emptyList()
        }
        if (out.isNotEmpty()) {
            buffer.addAll(0, out)
            historyOffset -= out.size
        }
        return out
    }

    private fun writeLine(entry: LogEntry) {
        try {
            sessionWriter?.apply {
                write(formatFileLine(entry))
                newLine()
            }
        } catch (e: Exception) {
            log.debug("Failed to mirror console entry to per-session file", e)
        }
    }

    private fun flushWriter() {
        try {
            sessionWriter?.flush()
        } catch (e: Exception) {
            log.debug("Failed to flush per-session file", e)
        }
    }

    private fun closeWriter() {
        try {
            sessionWriter?.close()
        } catch (_: Exception) {
        }
        sessionWriter = null
        sessionFile = null
    }

    private fun logsDir(): File =
        paths.logsDir.toFile().also { it.mkdirs() }

    /**
     * Serialise a [LogEntry] to its on-disk line. INFO stays `[HH:MM:SS] text`;
     * WARN / ERROR carry a marker after the timestamp so [parseFileLine] can
     * restore the severity on reload. Dividers write verbatim.
     */
    private fun formatFileLine(entry: LogEntry): String = when (entry.type) {
        LogType.DIVIDER -> entry.text
        LogType.INFO    -> "[${entry.timestamp}] ${entry.text}"
        LogType.WARN    -> "[${entry.timestamp}] $MARKER_WARN ${entry.text}"
        LogType.ERROR   -> "[${entry.timestamp}] $MARKER_ERROR ${entry.text}"
    }

    /** Inverse of [formatFileLine]; absent a marker the line is INFO. */
    private fun parseFileLine(line: String): LogEntry {
        if (line.startsWith("---") && line.endsWith("---")) {
            return LogEntry(line, LogType.DIVIDER, "")
        }
        if (line.length >= 11 && line[0] == '[' && line[9] == ']' && line[10] == ' ') {
            val ts = line.substring(1, 9)
            var rest = line.substring(11)
            val type = when {
                rest.startsWith("$MARKER_WARN ")  -> { rest = rest.removePrefix("$MARKER_WARN ");  LogType.WARN }
                rest.startsWith("$MARKER_ERROR ") -> { rest = rest.removePrefix("$MARKER_ERROR "); LogType.ERROR }
                else                              -> LogType.INFO
            }
            return LogEntry(rest, type, ts)
        }
        return LogEntry(line, LogType.INFO, "")
    }

    /**
     * Write [entries] to a fresh `console-export-*.log` in the on-disk format.
     * The Logs tab passes whatever it currently displays, so exporting a past
     * session writes that session -- not whatever the live buffer holds.
     */
    override fun export(entries: List<LogEntry>): String? = exportEntries(entries)?.path

    internal fun exportEntries(entries: List<LogEntry>): File? {
        return try {
            val fileName = "console-export-${fileDateFmt.format(Date())}.log"
            val file = File(logsDir(), fileName)
            file.bufferedWriter().use { writer ->
                entries.forEach { entry ->
                    writer.write(formatFileLine(entry))
                    writer.newLine()
                }
            }
            file
        } catch (_: Exception) { null }
    }

    /** Sends what is typed to [sink], the running game's input, until [detachCommandSink]. */
    fun attachCommandSink(sink: (String) -> Unit) {
        commandSink = sink
        accepting.value = true
    }

    fun detachCommandSink() {
        commandSink = null
        accepting.value = false
    }

    /** Best-effort write to the running game's stdin. No-op when none running. */
    fun sendCommand(text: String) {
        val payload = text.trimEnd('\n', '\r')
        if (payload.isEmpty()) return
        commandSink?.invoke(payload)
    }

    override fun addCommand(command: ConsoleCommand): AutoCloseable {
        local.update { all -> all + command }
        return AutoCloseable { local.update { all -> all.filterNot { it === command } } }
    }

    /** The command a typed key reaches, the one added last where two share it. */
    private fun commandFor(key: String): ConsoleCommand? = local.value.lastOrNull { key in it.keys }

    /**
     * Runs [command], printing what it prints here. One that may leave the typing
     * thread does, so reading the system or collecting never blocks whatever draws
     * the console. A command that throws says so here rather than vanishing.
     */
    private fun run(command: ConsoleCommand) {
        val print: (String, LogType) -> Unit = { text, type -> print(text, type) }
        if (command.offThread) commandScope.launch { runReporting(command, print) } else runReporting(command, print)
    }

    /**
     * Route a typed console line: a registered in-launcher command runs locally and
     * returns true; anything else is forwarded to the game's stdin (a no-op when no
     * game is running).
     *
     * While a game owns the input row the game gets the bare line first, and a
     * launcher command has to be asked for with a leading slash. `help` is the
     * most typed word at a server console and it belongs to the server. Before
     * the launcher had commands of its own the question could not come up. With
     * no game attached both spellings run locally, so the slash is a way to be
     * heard over the game rather than a syntax anyone has to learn.
     */
    override fun submit(text: String): Boolean {
        val trimmed = text.trim()
        val explicit = trimmed.startsWith("/")
        val command = commandFor(trimmed.removePrefix("/").lowercase())
        if (command != null && (explicit || commandSink == null)) { run(command); return true }
        sendCommand(text)
        return false
    }

    /**
     * The launcher's captured-session files for a pack, newest first. Matches
     * the `game-output-<sanitized-packId>-<stamp>.log` naming from
     * [startSession]. File-backed (off the live path).
     */
    override fun capturedSessions(packId: String): List<String> = capturedSessionFiles(packId).map { it.path }

    internal fun capturedSessionFiles(packId: String): List<File> {
        val prefix = "game-output-${sanitizeId(packId)}-"
        return runCatching {
            logsDir().listFiles { f ->
                f.isFile && f.name.startsWith(prefix) && f.name.endsWith(".log")
            }?.sortedByDescending { it.lastModified() }?.toList().orEmpty()
        }.getOrDefault(emptyList())
    }

    /**
     * Read a log file into a LogEntry list for a read-only file-backed view.
     * Handles both our captured format and a game's own log; every line is run
     * through [Redactor] on read and the result is tail-bounded by [limit].
     */
    override fun readLog(path: String, limit: Int): List<LogEntry> = readLogFile(File(path), limit)

    internal fun readLogFile(file: File, limit: Int = maxLines): List<LogEntry> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val lines = file.bufferedReader().useLines { seq -> seq.toList() }
            val tail = if (lines.size > limit) lines.subList(lines.size - limit, lines.size) else lines
            tail.map { parseDisplayLine(it) }
        }.getOrDefault(emptyList())
    }

    /** Redact + parse one external/captured log line for display. */
    private fun parseDisplayLine(raw: String): LogEntry {
        val redacted = Redactor.redact(raw)
        val base = parseFileLine(redacted)
        if (base.type != LogType.INFO) return base
        val mc = when {
            base.text.contains("/ERROR]") || base.text.contains("/FATAL]") -> LogType.ERROR
            base.text.contains("/WARN]")                                   -> LogType.WARN
            else                                                           -> LogType.INFO
        }
        return if (mc == base.type) base else base.copy(type = mc)
    }

    companion object {
        private const val MARKER_WARN  = "[WARN]"
        private const val MARKER_ERROR = "[ERROR]"

        /** How long [close] waits for the drainer to hand the writer back. */
        private const val CLOSE_ACK_TIMEOUT_MS = 5_000L

        /** How long a page of history is waited for before the scroll gives up on it. */
        private const val HISTORY_ACK_TIMEOUT_MS = 5_000L

        /** Filesystem-safe form of a pack/server id for log file names. */
        private fun sanitizeId(id: String): String =
            id.map { if (it.isLetterOrDigit() || it == '.' || it == '_' || it == '-') it else '_' }
                .joinToString("")
    }
}
