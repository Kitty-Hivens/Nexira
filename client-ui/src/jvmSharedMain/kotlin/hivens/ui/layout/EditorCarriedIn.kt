package hivens.ui.layout

import hivens.core.io.AtomicFiles
import hivens.core.io.readUtf8
import hivens.editor.EditorModule
import hivens.update.api.UpdateApi
import hivens.boot.screen.BootScreenModule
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
internal fun carryEditorIn(document: InterfaceDocument, steps: Path) =
    takeStep(document, steps, EDITOR_STEP) { withEditor(it, document.standard) }

/**
 * Puts the launcher's own update into the person's own document once, among the modules it names: a document saved
 * before the update was a module of its own names none, and without it the launcher would never update again. Done
 * and recorded the way [carryEditorIn] is, so a person who takes the update out afterwards keeps it out.
 */
internal fun carryUpdateIn(document: InterfaceDocument, steps: Path) =
    takeStep(document, steps, UPDATE_STEP) { withModule(it, UpdateApi.ID) }

/** Puts the launcher's boot screen into the person's own document once, the way [carryUpdateIn] does the update. */
internal fun carryBootScreenIn(document: InterfaceDocument, steps: Path) =
    takeStep(document, steps, BOOT_SCREEN_STEP) { withModule(it, BootScreenModule.ID) }

/** Changes the person's own document by [change] once, recorded in [steps] as [name]. */
private fun takeStep(document: InterfaceDocument, steps: Path, name: String, change: (Document) -> Document) {
    if (!document.writable) return
    val done = readDone(steps)
    if (name in done) return
    if (document.own.value) {
        val changed = change(document.document.value)
        if (changed != document.document.value && !document.update(change)) return
    }
    try {
        AtomicFiles.writeString(steps, Steps.json.encodeToString(Steps.serializer(), Steps(readDone(steps) + name)))
    } catch (e: Exception) {
        log.warn("Could not record the interface's step '{}', it is looked at again next start", name, e)
    }
}

/** [document] naming the module [id] among its modules. */
internal fun withModule(document: Document, id: String): Document =
    if (id in document.modules) document else document.copy(modules = document.modules + id)

/** [document] with the editor's module and, where its start composition has none, the editor's resident as [standard] has it. */
internal fun withEditor(document: Document, standard: Document): Document {
    val modules = withModule(document, EditorModule.ID).modules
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
        log.warn("The record of the interface's steps in {} could not be read, every step is looked at again", steps, e)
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

private const val EDITOR_STEP = "editor"
private const val UPDATE_STEP = "update"
private const val BOOT_SCREEN_STEP = "boot-screen"

/** Where under the data directory the steps done to the person's document are recorded, beside the document. */
internal const val INTERFACE_STEPS_FILE = "interface-steps.json"
private val EDITOR = WidgetKind("editor.arrange")
