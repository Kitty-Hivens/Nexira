package hivens.editor

import androidx.compose.runtime.Composable
import hivens.editor.presets.PresetRepository
import hivens.i18n.api.I18nApi
import hivens.i18n.api.LocalTranslator
import hivens.i18n.api.Strings
import hivens.look.cursor.api.CursorApi
import hivens.look.icon.api.IconApi
import hivens.look.manager.api.LookApi
import hivens.look.motion.api.MotionApi
import hivens.look.shape.api.ShapeApi
import hivens.look.surface.api.SurfaceApi
import hivens.pages.api.PagesApi
import hivens.widget.api.CompiledModule
import hivens.widget.api.HostFiles
import hivens.widget.api.InterfaceDocument
import hivens.widget.api.KeyContribution
import hivens.widget.api.LevelServices
import hivens.widget.api.ModuleContribution
import hivens.widget.api.ModuleKeys
import hivens.widget.api.ModuleList
import hivens.widget.api.ModuleStrings
import hivens.widget.api.WidgetRegistry
import hivens.widget.api.WidgetStates
import hivens.widget.api.flowSource
import hivens.widget.api.get
import hivens.widget.model.ApiVersion
import hivens.widget.model.ScopeLevel
import hivens.widget.model.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json

/**
 * The editor: the resident that arranges the composition it is drawn in. It changes the interface through the
 * kernel's document and the widgets' state and shows the module list through the kernel's, which it requires, so the
 * host hands them to it as it would to any module that declares them, and a build without it has no editor.
 */
object EditorModule : CompiledModule {
    const val ID: String = "nexira.editor"

    override val id: String = ID
    override val name: String = "editor.name"
    override val strings: ModuleStrings = ModuleStrings.resources(EditorModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(
        InterfaceDocument.API to InterfaceDocument.VERSION,
        ModuleList.API to ModuleList.VERSION,
    )

    // Where a widget shows is named by the screens the pages list, the words by the language module, and the kit it
    // is drawn with reads the look's axes, and the editor runs without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        PagesApi.ID to PagesApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        ShapeApi.ID to ShapeApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(EditorKeysContribution)
    override val widgets: WidgetRegistry get() = editorWidgets
}

/** The editor's own words in the person's language. */
@Composable
fun editorStrings(): Strings = LocalTranslator.current.strings(EditorModule.ID)

/**
 * What the editor keeps for the whole app: its one way to change the document, with the history it can step back
 * through, the presets, the module list, and the document itself. Made once, from what the module sees, and read by
 * the editor's widget through [Key].
 */
class EditorSession internal constructor(services: LevelServices, scope: CoroutineScope) : AutoCloseable {
    /** The document the host draws. */
    val document: InterfaceDocument = services.get()

    /** The modules the host loads. */
    val modules: ModuleList = services.get()

    private val states: WidgetStates = services.get()
    private val files: HostFiles = services.get()

    /** The presets, one file each in the folder the editor keeps them in. */
    val presets: PresetRepository = PresetRepository(files.claimed(PRESETS), PresetJson, files::publish)

    /** The editor's one way to change the document. */
    val editor: DocumentEditor = DocumentEditor(document, scope, copyState = states::copy)

    // What an undo or a preset can bring back, whose state the host keeps although the document holds none of it.
    private val held = states.hold { editor.heldIds() + presets.referencedInstanceIds() }

    override fun close() = held.close()

    companion object {
        /** The session, for the editor's widget. */
        val Key: SourceKey<EditorSession> = SourceKey("nexira.editor.session", ScopeLevel.App)

        /** The folder the presets are kept in, which a build before the editor's module kept them in too. */
        const val PRESETS: String = "presets"

        private val PresetJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; coerceInputValues = true }
    }
}

/**
 * The editor's keys: the session, the presets' folder it claims, and the commands its widget answers while it is
 * drawn ([EditorKeys]), which a composition's input fires by id.
 */
object EditorKeysContribution : KeyContribution {
    override val id: String = "editor.keys"
    override val label: String = "Editor"

    override fun declare(keys: ModuleKeys) {
        keys.files(EditorSession.PRESETS)
        keys.service(ScopeLevel.App, EditorSession::class) { context -> EditorSession(context.services, context.coroutineScope) }
        keys.source(EditorSession.Key) { app -> flowSource(MutableStateFlow(app.services.get<EditorSession>())) }
        keys.owned(EditorKeys.Toggle)
        keys.owned(EditorKeys.Undo)
        keys.owned(EditorKeys.Redo)
    }
}
