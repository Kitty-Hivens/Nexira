package dev.hivens.pages.api

import dev.hivens.widget.model.Composition
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.Config
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.ConfigLayout
import dev.hivens.widget.model.Document
import dev.hivens.widget.model.LayoutId
import dev.hivens.widget.model.SlotContent
import dev.hivens.widget.model.SlotId
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * What a person changed of the pages, read from and written to the host's own record: what each screen holds, the
 * screen it starts on, and what the record says nothing of left out of it.
 */
class PagesHostRecordTest {

    private val launcher = CompositionName("launcher")
    private val main = ConfigId("main")
    private val home = ScreenId("home")

    private val host = WidgetInstance(PagesHost.KIND, "host", children = mapOf(SlotId("home") to SlotContent(listOf(WidgetInstance(WidgetKind("screen.home"), "screen.home")))))

    private fun document(host: WidgetInstance = this.host, kept: Boolean = false): Document {
        val frame = WidgetKind("frame")
        val standing = if (kept) WidgetInstance(PagesHost.KIND, host.instanceId) else host
        val root = SlotContent(listOf(WidgetInstance(frame, "frame", children = mapOf(SlotId("body") to SlotContent(listOf(standing))))))
        return Document(
            start = launcher,
            compositions = mapOf(
                launcher to Composition(
                    start = main,
                    configs = mapOf(main to Config(layouts = listOf(ConfigLayout(LayoutId("main"), root)))),
                    singles = if (kept) mapOf(PagesHost.KIND to host) else emptyMap(),
                ),
            ),
        )
    }

    private fun Document.host() = assertNotNull(compositions.getValue(launcher).pagesHost())

    @Test
    fun `the host is found wherever it stands, and a composition without one has none`() {
        assertEquals(host, document().host())
        assertEquals(host, document(kept = true).host())
        assertNull(Composition(start = main).pagesHost())
    }

    @Test
    fun `a screen's content is put back or dropped`() {
        assertNull(document().withScreenContent(launcher, home, null).host().screenContent(home), "drawn by its module again")
        assertEquals(SlotContent(), document().withScreenContent(launcher, home, SlotContent()).host().screenContent(home))
    }

    @Test
    fun `a host kept once is changed in its record`() {
        val kept = document(kept = true).withScreenContent(launcher, home, SlotContent())
        assertEquals(SlotContent(), kept.compositions.getValue(launcher).singles.getValue(PagesHost.KIND).screenContent(home))
    }

    @Test
    fun `what equals a default is left out of the record, and a record that cannot be read reads as none`() {
        assertEquals(JsonObject(mapOf("start" to JsonPrimitive("home"))), host.withPagesHostProps(PagesHostProps(start = "home")).props)
        assertSame(host, host.withPagesHostProps(PagesHostProps()))
        val broken = host.copy(props = JsonObject(mapOf("start" to JsonObject(emptyMap()))))
        assertEquals(PagesHostProps(), broken.pagesHostProps())
    }

    @Test
    fun `a composition without a host is left as it is`() {
        val none = Document(start = launcher, compositions = mapOf(launcher to Composition(start = main)))
        assertSame(none, none.withScreenContent(launcher, home, SlotContent()))
        assertSame(none, none.withScreenContent(CompositionName("gone"), home, null))
    }
}
