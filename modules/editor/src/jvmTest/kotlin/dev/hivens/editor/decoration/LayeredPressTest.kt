package dev.hivens.editor.decoration

import dev.hivens.editor.DocumentStore
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.test.stopThenDelete
import dev.hivens.themes.Themes
import dev.hivens.editor.DocumentEditor
import dev.hivens.editor.dnd.DragController
import dev.hivens.editor.dnd.DragPayload
import dev.hivens.editor.dnd.DropTargetRegistry
import dev.hivens.editor.dnd.EditFocus
import dev.hivens.editor.dnd.WidgetKey
import dev.hivens.editor.dnd.pressBelongsTo
import dev.hivens.editor.slotChromeModifier
import dev.hivens.ui.theme.NxThemed
import dev.hivens.widget.api.WidgetDescriptor
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.FlowSpec
import dev.hivens.widget.model.LayoutId
import dev.hivens.widget.model.NodePath
import dev.hivens.widget.model.NodeRoot
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.JsonObject
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Tag

/**
 * A slot drawn over another, the centre's floating lane over the page, covers the whole page while what stands in it
 * draws nothing at rest. The hover outline named the widget on the page and a press went to the one in the lane. A press
 * is the named widget's now, wherever it is drawn.
 */
@Tag("integration")
class LayeredPressTest {

    private val dir = Files.createTempDirectory("layered-press")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    private object Descriptor : WidgetDescriptor {
        override val kind = WidgetKind("test.probe")
        override val displayName = "probe"
        override val removable = true

        @Composable
        override fun Render(instance: WidgetInstance) = Unit
    }

    private val composition = CompositionName("test")
    private val root = NodePath(composition, NodeRoot.Layout(ConfigId("home"), LayoutId("main")))
    private val page = root.child("centre", SlotId("body"))
    private val lane = root.child("centre", SlotId("bottom"))

    @Test
    fun `a press on a widget of the page goes to it, not to the lane drawn over the page`() =
        assertPressTakenBy(smallOnPage = true, expected = page to "hero")

    /** The other way up: the small widget stands in the upper layer, over a widget of the page that fills it. */
    @Test
    fun `a press on a widget of the lane goes to it, not to the page's widget beneath`() =
        assertPressTakenBy(smallOnPage = false, expected = lane to "pill")

    /** The widget [expected] names is drawn small at the top start, the other fills its layer, and a press lands on the small one. */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun assertPressTakenBy(smallOnPage: Boolean, expected: Pair<NodePath, String>) {
        val edit = DocumentEditor(DocumentStore({ Document(start = composition) }), scope)
        val drag = DragController()
        val registry = DropTargetRegistry()
        val onPage = WidgetInstance(Descriptor.kind, "hero", JsonObject(emptyMap()))
        val inLane = WidgetInstance(Descriptor.kind, "pill", JsonObject(emptyMap()))
        val selected = mutableStateOf<NodePath?>(null)

        @Composable
        fun chrome(path: NodePath, instance: WidgetInstance, content: @Composable () -> Unit) = EditableWidgetChrome(
            path = path, index = 0, descriptor = Descriptor, instance = instance,
            controller = drag, editor = edit, registry = registry, focus = EditFocus(),
            flow = FlowSpec(), dropTarget = null, dropIndex = -1,
            onRemove = {}, onEditProps = {}, onCommitDrop = {}, content = content,
        )

        fun slot(path: NodePath) = slotChromeModifier(path, false, registry, selected, { selected.value = it }, { _, _ -> }, {})

        val scene = ImageComposeScene(width = 300, height = 300, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize().then(slot(page))) {
                        chrome(page, onPage) { Box(if (smallOnPage) Modifier.size(100.dp) else Modifier.fillMaxSize()) }
                    }
                    Column(Modifier.fillMaxSize().then(slot(lane))) {
                        chrome(lane, inLane) { Box(if (smallOnPage) Modifier.fillMaxSize() else Modifier.size(100.dp)) }
                    }
                }
            }
        }
        try {
            var t = 0L
            fun frame() { t += 16_000_000L; scene.render(t) }
            frame()
            frame()
            assertEquals(WidgetKey(expected.first, expected.second), registry.widgetForPoint(Offset(50f, 50f)), "the outline is on the small widget")
            scene.sendPointerEvent(PointerEventType.Press, Offset(50f, 50f))
            frame()
            for (y in 60..120 step 10) {
                scene.sendPointerEvent(PointerEventType.Move, Offset(50f, y.toFloat()))
                frame()
            }
            val payload = assertNotNull(drag.active, "nothing was dragged").payload as DragPayload.ExistingWidget
            assertEquals(expected, payload.source to payload.instance.instanceId)
        } finally {
            scene.close()
        }
    }

    private object Container : WidgetDescriptor {
        override val kind = WidgetKind("test.container")
        override val displayName = "container"
        override val removable = true
        override val slots = listOf(SlotId("inner"))

        @Composable
        override fun Render(instance: WidgetInstance) = Unit
    }

    /**
     * A container whose content fills it and takes pointer input without consuming it, as a Material surface does, used
     * to swallow every press on its empty area: the content is drawn over the container's own press layer.
     */
    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `a press on a container's empty area goes to the container, through content that fills it`() {
        val edit = DocumentEditor(DocumentStore({ Document(start = composition) }), scope)
        val drag = DragController()
        val registry = DropTargetRegistry()
        val rail = WidgetInstance(Container.kind, "rail", JsonObject(emptyMap()))
        val scene = ImageComposeScene(width = 300, height = 300, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                Column {
                    EditableWidgetChrome(
                        path = page, index = 0, descriptor = Container, instance = rail,
                        controller = drag, editor = edit, registry = registry, focus = EditFocus(),
                        flow = FlowSpec(), dropTarget = null, dropIndex = -1,
                        onRemove = {}, onEditProps = {}, onCommitDrop = {},
                    ) {
                        Box(Modifier.size(100.dp, 250.dp).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
                    }
                }
            }
        }
        try {
            var t = 0L
            fun frame() { t += 16_000_000L; scene.render(t) }
            frame()
            frame()
            scene.sendPointerEvent(PointerEventType.Press, Offset(50f, 200f))
            frame()
            for (y in 190 downTo 120 step 10) {
                scene.sendPointerEvent(PointerEventType.Move, Offset(50f, y.toFloat()))
                frame()
            }
            val payload = assertNotNull(drag.active, "the container never heard the press").payload as DragPayload.ExistingWidget
            assertEquals("rail", payload.instance.instanceId)
        } finally {
            scene.close()
        }
    }

    @Test
    fun `the named widget takes a press, and so does the uppermost where the named one cannot hear it`() {
        val hero = WidgetKey(page, "hero")
        val pill = WidgetKey(lane, "pill")
        assertTrue(pressBelongsTo(hero, hero))
        assertTrue(pressBelongsTo(pill, null), "nothing named yet: the uppermost, as before")
        assertFalse(pressBelongsTo(pill, hero), "a widget of another slot can hear it, so it is that one's")

        val sibling = WidgetKey(page, "card")
        assertTrue(pressBelongsTo(hero, sibling), "a sibling under it in the same slot never hears the press")
        assertTrue(pressBelongsTo(hero, WidgetKey(page.child("card", SlotId("body")), "inner")), "nor anything inside that sibling")
        assertFalse(pressBelongsTo(hero, WidgetKey(page.child("hero", SlotId("body")), "inner")), "what is inside this widget had the press first")
        assertFalse(pressBelongsTo(WidgetKey(page.child("hero", SlotId("body")), "inner"), hero), "and the container is outside the child's slot")
    }
}
