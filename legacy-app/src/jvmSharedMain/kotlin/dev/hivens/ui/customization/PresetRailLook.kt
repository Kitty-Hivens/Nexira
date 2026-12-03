package dev.hivens.ui.customization

import dev.hivens.core.io.AtomicFiles
import dev.hivens.core.io.readUtf8
import dev.hivens.ui.widgets.shell.LEFT_RAIL
import dev.hivens.ui.widgets.shell.railProps
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.DocumentCodec
import dev.hivens.widget.model.DocumentRead
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.flatMapWidgets
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.util.stream.Collectors
import kotlin.io.path.isRegularFile
import kotlin.io.path.name

private val log = LoggerFactory.getLogger("dev.hivens.ui.customization.PresetRailLook")

/**
 * Carries the rail's selection a preset saved before the rail kept it in its own props into the rail's props of the
 * preset's document, for every preset under [presetsDir], and drops the customization saved beside the document. A
 * value migration: what the rail's record says of its own stays, and a preset carried over once carries nothing again.
 *
 * The host's own step on what it wrote before, so whatever reads the presets now never has to know the customization
 * file or the rail. A preset whose document this build does not read, or a file that is not a preset, is left as it is.
 */
internal fun carryRailLookIntoPresets(presetsDir: Path, json: Json) {
    if (!Files.isDirectory(presetsDir)) return
    val files = Files.list(presetsDir).use { stream -> stream.filter { it.isRegularFile() && it.name.endsWith(".json") }.collect(Collectors.toList()) }
    files.forEach { file ->
        try {
            carried(json.parseToJsonElement(readUtf8(file)) as? JsonObject ?: return@forEach, json)?.let { AtomicFiles.writeString(file, json.encodeToString(JsonElement.serializer(), it)) }
        } catch (e: Exception) {
            log.warn("Could not carry the rail's selection of the preset {} into its rail, left as it is", file, e)
        }
    }
}

/** [envelope] with its customization in its rail's props and gone from beside the document, or null where nothing changes. */
internal fun carried(envelope: JsonObject, json: Json): JsonObject? {
    val saved = envelope[CUSTOMIZATION] as? JsonObject ?: return null
    val document = envelope[DOCUMENT] ?: return null
    val read = DocumentCodec.read(json.encodeToString(JsonElement.serializer(), document)) as? DocumentRead.Whole ?: return null
    val settings = json.decodeFromJsonElement(CustomizationSettings.serializer(), saved)
    val railed = read.document.withRailLook(settings)
    return JsonObject(envelope - CUSTOMIZATION + (DOCUMENT to json.parseToJsonElement(DocumentCodec.write(railed))))
}

/**
 * [this] with [carried]'s selection in every left rail's props where the rail's record says nothing of it: the rail
 * draws the selection the preset was saved with, whatever the rail's defaults are where it is applied.
 */
internal fun Document.withRailLook(carried: CustomizationSettings): Document {
    if (carried == CustomizationSettings()) return this
    val look = carried.railProps()
    fun railed(widget: WidgetInstance) = if (widget.kind != LEFT_RAIL) widget else widget.copy(props = JsonObject(look + widget.props))
    // A rail the composition has once keeps its record among the singles, which the rewrite of what stands leaves.
    val records = copy(compositions = compositions.mapValues { (_, c) -> c.copy(singles = c.singles.mapValues { (_, record) -> railed(record) }) })
    return compositions.keys.fold(records) { document, name -> document.flatMapWidgets(name) { listOf(railed(it)) } }
}

private const val CUSTOMIZATION = "customization"
private const val DOCUMENT = "document"
