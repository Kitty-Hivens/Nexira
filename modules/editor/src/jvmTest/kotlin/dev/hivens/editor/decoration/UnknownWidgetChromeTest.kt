package dev.hivens.editor.decoration

import dev.hivens.editor.DocumentStore
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import dev.hivens.test.stopThenDelete
import dev.hivens.themes.Themes
import dev.hivens.editor.DocumentEditor
import dev.hivens.editor.dnd.DragController
import dev.hivens.editor.dnd.DropTargetRegistry
import dev.hivens.editor.dnd.EditFocus
import dev.hivens.editor.dnd.WidgetKey
import dev.hivens.ui.theme.NxThemed
import dev.hivens.widget.api.LocalDocument
import dev.hivens.widget.api.LocalUnknownWidgetDecorator
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.UnknownWidgetDecorator
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.api.WidgetRegistry
import dev.hivens.widget.model.Composition
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.Config
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.ConfigLayout
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.LayoutId
import dev.hivens.widget.model.NodePath
import dev.hivens.widget.model.NodeRoot
import dev.hivens.widget.model.Placement
import dev.hivens.widget.model.SlotContent
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import dev.hivens.widget.model.contentAt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * A widget whose module is not loaded stands in the editor in the chrome every widget wears: the pointer finds it, and
 * a drag moves it, with what the record carries kept as it was.
 */
@Tag("integration")
class UnknownWidgetChromeTest {

    private val dir = Files.createTempDirectory("unknown-widget-chrome")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    private val composition = CompositionName("test")
    private val path = NodePath(composition, NodeRoot.Layout(ConfigId("home"), LayoutId("main")))
    private val start = Placement(x = 10f, y = 10f, width = 160f, height = 60f)
    private val gone = WidgetInstance(WidgetKind("gone.module.widget"), "u1", placement = start)

    private val nothing = object : WidgetRegistry {
        override fun all(): Map<WidgetKind, WidgetDescriptor> = emptyMap()
        override fun get(kind: WidgetKind): WidgetDescriptor? = null
    }

    private fun store(): DocumentStore {
        val root = SlotContent(widgets = listOf(gone), flow = null)
        val config = Config(layouts = listOf(ConfigLayout(LayoutId("main"), root)))
        val document = Document(start = composition, compositions = mapOf(composition to Composition(start = ConfigId("home"), configs = mapOf(ConfigId("home") to config))))
        return DocumentStore({ document }).also { it.takeOwn() }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `a widget of a kind nobody has is found by the pointer and moved by a drag`() {
        val store = store()
        val edit = DocumentEditor(store, scope).also { it.reportEditing(true) }
        val registry = DropTargetRegistry()
        val controller = DragController()
        // As the editor's host wires it: the stand-in declaration, no panel to open.
        val unknown: UnknownWidgetDecorator = { at, index, instance ->
            EditableWidgetChrome(
                path = at, index = index, descriptor = UnknownWidget(instance.kind), instance = instance,
                controller = controller, editor = edit, registry = registry, focus = EditFocus(),
                flow = null, dropTarget = null, dropIndex = -1,
                onRemove = {}, onEditProps = null, onCommitDrop = {},
            ) { UnsupportedWidgetPlaceholder(instance) }
        }
        val scene = ImageComposeScene(width = 400, height = 300, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                val document by store.document.collectAsState()
                CompositionLocalProvider(
                    LocalDocument provides document,
                    LocalWidgetRegistry provides nothing,
                    LocalUnknownWidgetDecorator provides unknown,
                ) {
                    SlotRenderer(path, Modifier.fillMaxSize())
                }
            }
        }
        try {
            var t = 0L
            fun frame() { t += 16_000_000L; scene.render(t) }
            frame()
            frame()
            assertEquals(WidgetKey(path, "u1"), registry.widgetForPoint(Offset(40f, 30f)), "the chrome reports where it is")

            scene.sendPointerEvent(PointerEventType.Press, Offset(40f, 30f))
            frame()
            for (step in 1..5) {
                scene.sendPointerEvent(PointerEventType.Move, Offset(40f + step * 10f, 30f + step * 6f))
                frame()
            }
            scene.sendPointerEvent(PointerEventType.Release, Offset(90f, 60f))
            frame()
            frame()
            runBlocking { edit.awaitWrites() }

            val moved = store.document.value.contentAt(path)!!.widgets.single()
            assertEquals(start.copy(x = 60f, y = 40f), moved.placement)
            assertEquals(gone.kind, moved.kind, "the record is the same widget, only moved")
            assertTrue(edit.canUndo)
        } finally {
            scene.close()
        }
    }
}
