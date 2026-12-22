package dev.hivens.ui.customization

import dev.hivens.files.AtomicFiles
import dev.hivens.files.readUtf8
import dev.hivens.ui.layout.namesLibraryPage
import dev.hivens.ui.layout.withLibraryAtHome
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

private val log = LoggerFactory.getLogger("dev.hivens.ui.customization.PresetsCarriedOver")

/**
 * Carries what an older build saved in the presets under [presetsDir] into the shape this one draws. The rail's selection
 * saved beside a document goes into the rail's props, and what the rail's record says of its own stays. A document saved
 * while the packs had a page of their own gets them on its home as [standard] has them, since nothing draws that page any
 * more. A preset carried over once carries nothing again.
 *
 * The host's own step on what it wrote before, so whatever reads the presets never has to know either. A preset whose
 * document this build does not read, or a file that is not a preset, is left as it is.
 */
internal fun carryPresetsOver(presetsDir: Path, json: Json, standard: Document) {
    if (!Files.isDirectory(presetsDir)) return
    val files = Files.list(presetsDir).use { stream -> stream.filter { it.isRegularFile() && it.name.endsWith(".json") }.collect(Collectors.toList()) }
    files.forEach { file ->
        try {
            carried(json.parseToJsonElement(readUtf8(file)) as? JsonObject ?: return@forEach, json, standard)?.let { AtomicFiles.writeString(file, json.encodeToString(JsonElement.serializer(), it)) }
        } catch (e: Exception) {
            log.warn("Could not carry the preset {} over, left as it is", file, e)
        }
    }
}

/** [envelope] carried over, with nothing beside its document, or null where nothing changes. */
private fun carried(envelope: JsonObject, json: Json, standard: Document): JsonObject? {
    val saved = envelope[CUSTOMIZATION] as? JsonObject
    val document = envelope[DOCUMENT] ?: return null
    val read = (DocumentCodec.read(json.encodeToString(JsonElement.serializer(), document)) as? DocumentRead.Whole)?.document ?: return null
    val paged = namesLibraryPage(read)
    if (saved == null && !paged) return null
    val railed = if (saved == null) read else read.withRailLook(json.decodeFromJsonElement(CustomizationSettings.serializer(), saved))
    val next = if (paged) withLibraryAtHome(railed, standard) else railed
    return JsonObject(envelope - CUSTOMIZATION + (DOCUMENT to json.parseToJsonElement(DocumentCodec.write(next))))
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
