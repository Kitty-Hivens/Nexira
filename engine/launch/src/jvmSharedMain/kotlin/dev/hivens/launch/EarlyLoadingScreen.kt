package dev.hivens.launch

import dev.hivens.files.readUtf8
import dev.hivens.files.AtomicFiles
import dev.hivens.files.resolveWithinRoot
import dev.hivens.machine.OS
import dev.hivens.launch.api.loader.ScreenSwitch
import java.nio.file.Files
import java.nio.file.Path
import java.util.stream.Collectors

/**
 * The window a loader opens while mods load, before Minecraft has one of its own, and how it is set for one launch.
 *
 * Which loader has one, and how it is turned off, is the loader's to say ([ScreenSwitch]). The trouble with one is the
 * same for all: it draws on its own thread with vsync forced on, FML holds a lock across every
 * buffer swap, and when Minecraft takes the window over, it waits one second for that
 * lock and ends the launch if it does not get it: "trouble handing off the window,
 * tried for 1 second". On Wayland a surface on a workspace nobody is looking at
 * gets no frame callbacks, so the swap blocks until the user comes back. A large
 * pack loads for a minute, and a minute is long enough to look away.
 *
 * A screen switched by a key of a config file is set in the file and put back after the game. One switched by a JVM
 * argument is [GameCommandBuilder]'s to pass.
 */
object EarlyLoadingScreen {

    val waylandSession: Boolean = OS.isLinux && !System.getenv("WAYLAND_DISPLAY").isNullOrBlank()

    /**
     * Whether the screen will open for an instance whose choice is [choice].
     * [packValue] is what the pack's own config says, which is the answer only
     * when neither the player nor the session decides it.
     */
    fun effective(choice: Boolean?, packValue: Boolean?, waylandSession: Boolean = this.waylandSession): Boolean =
        enforced(choice, waylandSession) ?: packValue ?: true

    /**
     * The value a launch enforces, or null to leave the pack's own config alone.
     *
     * A choice the player made is enforced in both directions. Turning the screen
     * back on has to undo the `false` an earlier launch wrote, and a pack that
     * ships it off gets it on when the player asked for that.
     */
    fun enforced(choice: Boolean?, waylandSession: Boolean = this.waylandSession): Boolean? =
        choice ?: false.takeIf { waylandSession }

    /**
     * Sets the key of [switch] in its file under [gameDir] to [enabled] and leaves every other line as it was. Returns
     * whether the file changed, which a screen no file switches never does.
     *
     * A loader fills in whatever keys a file is missing and rewrites it, so a file
     * holding only this line is a valid one. What it does not survive is a file it
     * cannot parse, which fails the launch outright, so the write is atomic and a
     * missing key goes at the top: below a `[table]` header of a TOML file it would land inside
     * that table.
     */
    internal fun writeConfig(gameDir: Path, switch: ScreenSwitch, enabled: Boolean): Boolean {
        val key = KeyInFile.of(switch) ?: return false
        val file = key.under(gameDir)
        val doc = Lines.read(file)
        val at = key.lineIn(doc.lines)
        val updated = if (at >= 0) {
            val m = key.line.matchEntire(doc.lines[at])!!
            if (m.groupValues[VALUE].trim() == enabled.toString()) return false
            // Only the value changes. The key keeps its spelling and indent, and a
            // comment after it stays where the pack put it.
            doc.lines.toMutableList().also { it[at] = m.groupValues[PREFIX] + enabled + m.groupValues[REST] }
        } else {
            listOf(key.written(enabled)) + doc.lines
        }
        // Through a link rather than over it: a config shared between instances by
        // a symbolic link stays shared.
        val target = if (Files.isSymbolicLink(file)) file.toRealPath() else file
        AtomicFiles.writeString(target, doc.render(updated))
        return true
    }

    /**
     * Sets the screen for one launch, keeping what was there so [restore] can put
     * it back. Returns whether the file changed.
     *
     * The file is often the pack's own, and the pack's files are tracked by a
     * hash of the whole file. One line changed by the launcher reads, to an
     * update, as a player's edit, so the pack's next version of the file was set
     * aside as a conflict, and to a repair as damage, restored and rewritten on
     * every launch. Put back after the game, the file between sessions is the
     * pack's again, byte for byte.
     *
     * Anything left over from a session that ended without its restore is put
     * back first, so the copy kept now is the pack's and not the launcher's.
     */
    internal fun prepare(gameDir: Path, switch: ScreenSwitch, enabled: Boolean): Boolean {
        restore(gameDir)
        val key = KeyInFile.of(switch) ?: return false
        val file = key.under(gameDir)
        val existed = Files.exists(file)
        val original = if (existed) readUtf8(file) else ""
        val record = gameDir.resolve(RECORD)
        // Written before the config, so a crash between the two leaves a record
        // of a file that was never changed, which restores to itself.
        AtomicFiles.writeString(
            record,
            "wrote=$enabled\nexisted=$existed\nformat=${key.format.name}\nfile=${key.file}\nkey=${key.key}\n$RECORD_SEPARATOR\n$original",
        )
        val changed = runCatching { writeConfig(gameDir, switch, enabled) }
            .onFailure { Files.deleteIfExists(record) }
            .getOrThrow()
        if (!changed) Files.deleteIfExists(record)
        return changed
    }

    /**
     * Puts back what [prepare] replaced. Returns whether anything was put back. The record says which file and key it
     * was, so a loader that has left the build since is not needed for it.
     *
     * Only while the value it wrote is still there: a value that changed during
     * the session was changed by someone on purpose, and that stands. A file that
     * did not exist before goes again, since whatever is there now was made for
     * this launch.
     */
    fun restore(gameDir: Path): Boolean = RECORDS.count { restoreFrom(gameDir, gameDir.resolve(it)) } > 0

    private fun restoreFrom(gameDir: Path, record: Path): Boolean {
        if (!Files.exists(record)) return false
        val text = readUtf8(record)
        val head = text.substringBefore("\n$RECORD_SEPARATOR\n", missingDelimiterValue = "")
        val original = text.substringAfter("\n$RECORD_SEPARATOR\n", missingDelimiterValue = "")
        val fields = head.lines().associate { it.substringBefore('=') to it.substringAfter('=', "") }
        val wrote = fields["wrote"]?.toBooleanStrictOrNull()
        val existed = fields["existed"]?.toBooleanStrictOrNull()
        val key = keyOf(fields)
        var restored = false
        if (wrote != null && existed != null && key != null && read(gameDir, key) == wrote) {
            val file = key.under(gameDir)
            if (existed) {
                val target = if (Files.isSymbolicLink(file)) file.toRealPath() else file
                AtomicFiles.writeString(target, original)
            } else {
                Files.deleteIfExists(file)
            }
            restored = true
        }
        Files.deleteIfExists(record)
        return restored
    }

    /** The key a record is of, null for a record that does not read. */
    private fun keyOf(fields: Map<String, String>): KeyInFile? {
        val file = fields["file"] ?: return KeyInFile(Format.Toml, "config/fml.toml", "earlyWindowControl")
        val format = Format.entries.firstOrNull { it.name == fields["format"] } ?: return null
        return KeyInFile(format, file, fields["key"] ?: return null)
    }

    /**
     * [restore] for every instance under [instancesDir]: what a session left
     * behind when the launcher closed before the game did, or did not close at
     * all. A running game has read its config long before, so this is safe with
     * one still open.
     */
    fun restoreAll(instancesDir: Path): Int {
        if (!Files.isDirectory(instancesDir)) return 0
        return Files.list(instancesDir).use { dirs ->
            dirs.filter { dir -> Files.isDirectory(dir) && RECORDS.any { Files.exists(dir.resolve(it)) } }.collect(Collectors.toList())
        }.count { dir -> runCatching { restore(dir) }.getOrDefault(false) }
    }

    /**
     * What the key of [switch] is set to in its file under [gameDir], or null when the file or the key is missing, the
     * value is not a boolean, or no file switches the screen. A loader reads a missing key as true.
     */
    fun readConfig(gameDir: Path, switch: ScreenSwitch): Boolean? = KeyInFile.of(switch)?.let { read(gameDir, it) }

    private fun read(gameDir: Path, key: KeyInFile): Boolean? {
        val file = key.under(gameDir)
        if (!Files.exists(file)) return null
        val lines = Lines.read(file).lines
        val at = key.lineIn(lines)
        if (at < 0) return null
        return key.line.matchEntire(lines[at])!!.groupValues[VALUE].trim().toBooleanStrictOrNull()
    }

    private enum class Format { Toml, Properties }

    /** A key of a config file, [file] named from the folder of the game. */
    private class KeyInFile(val format: Format, val file: String, val key: String) {

        /**
         * The key, then its value, then whatever follows the value. In TOML the key may be bare or quoted either way: a
         * quoted key is the same key, and missing it meant a second
         * definition was added above, which the parser refuses outright.
         */
        val line: Regex = Regex.escape(key).let { name ->
            when (format) {
                Format.Toml -> Regex("""^(\s*(["']?)$name\2\s*=\s*)([^#\r\n]*?)(\s*(?:#.*)?)$""")
                Format.Properties -> Regex("""^(\s*()$name\s*[=:]\s*)([^\r\n]*?)(\s*)$""")
            }
        }

        /** The file under [gameDir], refused where the name leads out of it. */
        fun under(gameDir: Path): Path = resolveWithinRoot(gameDir, file)

        /** The top-level line that sets the key, or -1. In TOML a key below a `[table]` header is that table's. */
        fun lineIn(lines: List<String>): Int {
            for ((i, each) in lines.withIndex()) {
                if (format == Format.Toml && TABLE_HEADER.matches(each)) return -1
                if (line.matches(each)) return i
            }
            return -1
        }

        fun written(value: Boolean): String = if (format == Format.Toml) "$key = $value" else "$key=$value"

        companion object {
            fun of(switch: ScreenSwitch): KeyInFile? = when (switch) {
                is ScreenSwitch.JvmArgument -> null
                is ScreenSwitch.TomlKey -> KeyInFile(Format.Toml, switch.file, switch.key)
                is ScreenSwitch.PropertiesKey -> KeyInFile(Format.Properties, switch.file, switch.key)
            }
        }
    }

    /**
     * A config file as lines, with what a line list loses kept aside: a byte-order
     * mark and the line ending the file uses. A pack written on Windows ships CRLF,
     * and rewriting it as LF turned one changed value into a whole-file diff.
     */
    private class Lines(val bom: Boolean, val eol: String, val lines: List<String>, val trailingEol: Boolean) {

        fun render(updated: List<String>): String =
            (if (bom) BOM else "") + updated.joinToString(eol) + (if (trailingEol || updated.isNotEmpty()) eol else "")

        companion object {
            fun read(file: Path): Lines {
                if (!Files.exists(file)) return Lines(bom = false, eol = "\n", lines = emptyList(), trailingEol = false)
                var text = readUtf8(file)
                val bom = text.startsWith(BOM)
                if (bom) text = text.removePrefix(BOM)
                val eol = if (text.contains("\r\n")) "\r\n" else "\n"
                val trailing = text.endsWith("\n")
                val body = if (trailing) text.removeSuffix("\n").removeSuffix("\r") else text
                val lines = if (body.isEmpty()) emptyList() else body.split(eol)
                return Lines(bom, eol, lines, trailing)
            }
        }
    }

    /** Beside the launcher's other per-instance files, where no pack puts anything. */
    private const val RECORD = ".nexira-loading-screen"

    /** Where a record can lie. The second is what a launcher up to 2.5.2 left, which names no file: its one was FML's. */
    private val RECORDS = listOf(RECORD, ".nexira-fml-toml")
    private const val RECORD_SEPARATOR = "--- original ---"

    private const val BOM = "\uFEFF"
    private const val PREFIX = 1
    private const val VALUE = 3
    private const val REST = 4
    private val TABLE_HEADER = Regex("""^\s*\[.*$""")
}
