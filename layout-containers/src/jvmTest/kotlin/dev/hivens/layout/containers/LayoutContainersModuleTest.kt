package dev.hivens.layout.containers

import dev.hivens.widget.api.widgets
import dev.hivens.widget.model.PropLabel
import kotlinx.serialization.ExperimentalSerializationApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What the module brings: its widgets, each able to build what the editor and the document ask of it, named in its own words. */
class LayoutContainersModuleTest {

    @Test
    fun `the module brings the containers and the spacer`() {
        assertEquals(
            setOf("container.fill", "container.group", "container.tabs", "home.new.spacer"),
            LayoutContainersModule.widgets.all().keys.map { it.value }.toSet(),
        )
    }

    @OptIn(ExperimentalSerializationApi::class)
    @Test
    fun `every widget builds its plane, its props and their default, and is named in the module's words`() {
        val english = LayoutContainersModule.strings.tables.getValue("en")
        LayoutContainersModule.widgets.all().values.forEach { widget ->
            widget.defaultSurface
            widget.defaultPropsJson
            assertTrue(widget.displayName in english, "${widget.kind.value} is named by ${widget.displayName}")
            val props = widget.propsSerializer?.descriptor ?: return@forEach
            (0 until props.elementsCount).flatMap { props.getElementAnnotations(it) }.filterIsInstance<PropLabel>().forEach {
                assertTrue(it.value in english, "${widget.kind.value} labels a property ${it.value}")
            }
        }
    }
}
