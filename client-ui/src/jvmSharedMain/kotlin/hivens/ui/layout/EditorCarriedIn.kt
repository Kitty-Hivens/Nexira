package hivens.ui.layout

import hivens.core.io.AtomicFiles
import hivens.core.io.readUtf8
import hivens.editor.EditorModule
import hivens.widget.api.InterfaceDocument
import hivens.widget.model.Document
import hivens.widget.model.WidgetKind
import hivens.widget.model.widgets
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

private val log = LoggerFactory.getLogger("hivens.ui.layout.EditorCarriedIn")

/**
 * Puts the editor into the person's own document once, the way the standard document has it: the editor's module
 * among the modules it names, and the editor's resident in its start composition, its record as the standard one
 * keeps it. A document saved before the editor was a module of its own and a resident names neither, and without the
 * editor there is no way to arrange it or go back to the standard one.
 *
 * A value step over what is there, done once for the data directory and recorded in [steps]: a person who takes the
 * editor out of their document afterwards keeps it out. Nothing is done to a document the launcher does not write,
 * and the step waits for a start where it does. The standard document has the editor already, so where the person
 * keeps none of their own the step is recorded and nothing changed.
 */
internal fun carryEditorIn(document: InterfaceDocument, steps: Path) {
    if (!document.writable) return
    val done = readDone(steps)
    if (STEP in done) return
    if (document.own.value) {
        val carried = withEditor(document.document.value, document.standard)
        if (carried != document.document.value && !document.update { withEditor(it, document.standard) }) return
    }
    try {
        AtomicFiles.writeString(steps, Steps.json.encodeToString(Steps.serializer(), Steps(done + STEP)))
    } catch (e: Exception) {
        log.warn("Could not record that the editor was put into the interface, it is looked at again next start", e)
    }
}

/** [document] with the editor's module and, where its start composition has none, the editor's resident as [standard] has it. */
internal fun withEditor(document: Document, standard: Document): Document {
    val modules = if (EditorModule.ID in document.modules) document.modules else document.modules + EditorModule.ID
    val name = document.start
    val composition = document.compositions[name] ?: return document.copy(modules = modules)
    val record = standard.compositions.values.flatMap { it.residents.widgets }.firstOrNull { it.kind == EDITOR } ?: return document.copy(modules = modules)
    if (composition.widgets().any { it.kind == EDITOR }) return document.copy(modules = modules)
    val residents = composition.residents.copy(widgets = composition.residents.widgets + record)
    return document.copy(modules = modules, compositions = document.compositions + (name to composition.copy(residents = residents)))
}

private fun readDone(steps: Path): Set<String> {
    if (!Files.isRegularFile(steps)) return emptySet()
    return try {
        Steps.json.decodeFromString(Steps.serializer(), readUtf8(steps)).done
    } catch (e: Exception) {
        log.warn("The record of the interface's steps in {} could not be read, the editor's step is looked at again", steps, e)
        emptySet()
    }
}

/** The one-time steps done to the person's document in this data directory, by name. */
@Serializable
private data class Steps(val done: Set<String> = emptySet()) {
    companion object {
        val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    }
}

private const val STEP = "editor"

/** Where under the data directory the steps done to the person's document are recorded, beside the document. */
internal const val INTERFACE_STEPS_FILE = "interface-steps.json"
private val EDITOR = WidgetKind("editor.arrange")
