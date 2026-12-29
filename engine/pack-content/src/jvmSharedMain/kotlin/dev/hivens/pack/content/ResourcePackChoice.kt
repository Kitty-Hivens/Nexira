package dev.hivens.pack.content

import dev.hivens.files.AtomicFiles
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

/**
 * Which resource packs are switched on: the `resourcePacks` line of [OPTIONS].
 *
 * A build may ship that file, and the game rewrites it on every exit, so the one on disk is the player's and does not tell
 * what the build asked for. That is kept apart, in [InstanceState.RESOURCE_PACKS], for the next build to be compared with.
 */
object ResourcePackChoice {
    const val OPTIONS = "options.txt"

    private const val SELECTED = "resourcePacks"

    /** The lines the selection takes up. The second names those of the first the game calls made for another version. */
    private val KEYS = listOf(SELECTED, "incompatibleResourcePacks")

    private val log = LoggerFactory.getLogger(ResourcePackChoice::class.java)

    /**
     * The packs [options] switches on, in the game's order: a file by its name, one built in by its id. Null where it has
     * no such line, or one that cannot be read.
     */
    fun selectedIn(options: ByteArray): List<String>? {
        val line = options.decodeToString().lineSequence().firstOrNull { keyOf(it) == SELECTED } ?: return null
        return runCatching {
            Json.parseToJsonElement(line.substringAfter(':')).jsonArray.map { it.jsonPrimitive.content.removePrefix("file/") }
        }.getOrNull()
    }

    /**
     * The options of a pack that goes to a build which ships [shipped], over the [players] own.
     *
     * The selection is the player's, until a build selects other packs than the one before it did, [before]: then it is the
     * build's. With null for [before] nothing tells whose the selection there is, so it stays. Every other line is the
     * player's where [othersArePlayers], and the build's where not.
     */
    fun merge(players: ByteArray, shipped: ByteArray, before: List<String>?, othersArePlayers: Boolean): ByteArray {
        val selected = selectedIn(shipped)
        val from = if (selected == null || before == null || selected == before) players else shipped
        val others = if (othersArePlayers) players else shipped
        return if (from === others) others else withSelection(others, from)
    }

    /** [options] with the selection of [from] in place of its own, and as it is where [from] has none. */
    private fun withSelection(options: ByteArray, from: ByteArray): ByteArray {
        // Latin-1 gives every byte back as it was, whatever encoding the game wrote the names in.
        val taken = from.toString(Charsets.ISO_8859_1).lines().filter { keyOf(it) in KEYS }.associateBy(::keyOf)
        if (SELECTED !in taken) return options
        val text = options.toString(Charsets.ISO_8859_1)
        val lines = text.lines().dropLastWhile { it.isEmpty() }
        val present = lines.mapTo(HashSet(), ::keyOf)
        val merged = lines.map { taken[keyOf(it)] ?: it } + taken.filterKeys { it !in present }.values
        val end = if ("\r\n" in text) "\r\n" else "\n"
        return merged.joinToString(end, postfix = end).toByteArray(Charsets.ISO_8859_1)
    }

    /** [options] with the packs [names] out of its selection, or as it is where none of them is in it or it is no UTF-8. */
    fun without(options: ByteArray, names: Set<String>): ByteArray {
        val text = options.decodeToString()
        if (!text.toByteArray().contentEquals(options)) return options
        val line = text.lineSequence().firstOrNull { keyOf(it) == SELECTED } ?: return options
        val selected = runCatching { Json.parseToJsonElement(line.substringAfter(':')).jsonArray }.getOrNull() ?: return options
        val left = selected.filter { it.jsonPrimitive.content.removePrefix("file/") !in names }
        if (left.size == selected.size) return options
        return text.replaceFirst(line, "$SELECTED:${JsonArray(left)}").toByteArray()
    }

    /** What the installed build switched on, or null where nothing here tells. Empty: it left that to the game. */
    fun ofBuild(clientDir: Path): List<String>? {
        val file = clientDir.resolve(InstanceState.RESOURCE_PACKS)
        if (!Files.isRegularFile(file)) return null
        return runCatching { Files.readAllLines(file).filter { it.isNotBlank() } }
            .onFailure { log.warn("resource packs: unreadable {}, ignoring it", file, it) }
            .getOrNull()
    }

    /** Keeps [selected] as what the build now in [clientDir] switches on. */
    fun recordBuild(clientDir: Path, selected: List<String>) {
        // Replaced whole, like the roster: a snapshot hardlinks it.
        runCatching { AtomicFiles.writeString(clientDir.resolve(InstanceState.RESOURCE_PACKS), selected.joinToString("\n")) }
            .onFailure { log.warn("resource packs: could not keep what the build switches on in {}", clientDir, it) }
    }

    private fun keyOf(line: String): String = line.substringBefore(':')
}
