package dev.hivens.editor

import dev.hivens.window.input.api.WindowInputApi
import dev.hivens.rails.api.RailsApi
import dev.hivens.system.api.SystemApi
import dev.hivens.ui.nx.NxUi
import dev.hivens.ui.layers.UiLayersApi
import androidx.compose.runtime.Composable
import dev.hivens.editor.presets.PresetRepository
import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.i18n.api.Strings
import dev.hivens.look.cursor.api.CursorApi
import dev.hivens.look.icon.api.IconApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.look.motion.api.MotionApi
import dev.hivens.look.shape.api.ShapeApi
import dev.hivens.look.surface.api.SurfaceApi
import dev.hivens.pages.api.PagesApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.scope.KeyContribution
import dev.hivens.services.LevelServices
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleList
import dev.hivens.module.api.ModuleStrings
import dev.hivens.widget.api.WidgetStates
import dev.hivens.scope.flowSource
import dev.hivens.widget.api.widgetsOf
import dev.hivens.services.get
import dev.hivens.module.ApiVersion
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

private val log = LoggerFactory.getLogger("EditorSession")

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
        NxUi.ID to NxUi.VERSION,
        UiLayersApi.ID to UiLayersApi.VERSION,
        InterfaceDocument.API to InterfaceDocument.VERSION,
        ModuleList.API to ModuleList.VERSION,
    )

    // Where a widget shows is named by the screens the pages list, the words by the language module, and the kit it
    // is drawn with reads the look's axes, and the editor runs without any of them.
    override val uses: Map<String, ApiVersion> = mapOf(
        WindowInputApi.ID to WindowInputApi.VERSION,
        RailsApi.ID to RailsApi.VERSION,
        SystemApi.ID to SystemApi.VERSION,
        PagesApi.ID to PagesApi.VERSION,
        I18nApi.ID to I18nApi.VERSION,
        LookApi.ID to LookApi.VERSION,
        MotionApi.ID to MotionApi.VERSION,
        ShapeApi.ID to ShapeApi.VERSION,
        SurfaceApi.ID to SurfaceApi.VERSION,
        IconApi.ID to IconApi.VERSION,
        CursorApi.ID to CursorApi.VERSION,
    )
    override val contributions: List<ModuleContribution> = listOf(EditorKeysContribution, widgetsOf(editorWidgets))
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
    val editor: DocumentEditor = DocumentEditor(
        document,
        scope,
        copyState = states::copy,
        keepFound = { found ->
            scope.launch(Dispatchers.IO) {
                runCatching { presets.save(PresetRepository.FOUND, found) }.onFailure { log.warn("The interface as it was before arranging could not be kept", it) }
            }
        },
    )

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
