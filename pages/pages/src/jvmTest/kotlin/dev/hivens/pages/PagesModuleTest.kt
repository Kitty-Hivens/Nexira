package dev.hivens.pages

import dev.hivens.pages.api.PagesHost
import dev.hivens.pages.api.PagesHostProps
import dev.hivens.pages.api.ScreenContribution
import dev.hivens.pages.api.ScreenId
import dev.hivens.pages.api.ScreenView
import dev.hivens.pages.api.withPagesHostProps
import dev.hivens.module.api.TakenContribution
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The screens a composition can show and the one it starts on: what the modules brought, each id once, and the one the
 * host's record names to start on.
 */
class PagesModuleTest {

    private fun brought(module: String, id: String, icon: String? = null) =
        TakenContribution(module, ScreenContribution(id, "$id.label", WidgetKind("screen.$id"), icon))

    private fun host(props: PagesHostProps) = WidgetInstance(PagesHost.KIND, "host").withPagesHostProps(props)

    private val contributed = listOf(brought("launcher", "home", icon = "home"), brought("launcher", "library"), brought("other", "home"))

    @Test
    fun `a screen is the first module's to bring its id, under the module's words`() {
        assertEquals(
            listOf(
                ScreenView(ScreenId("home"), "home.label", owner = "launcher", icon = "home", kind = WidgetKind("screen.home")),
                ScreenView(ScreenId("library"), "library.label", owner = "launcher", kind = WidgetKind("screen.library")),
            ),
            screensOf(contributed),
        )
    }

    @Test
    fun `a host record that cannot be read starts on the first screen`() {
        val broken = WidgetInstance(PagesHost.KIND, "host", props = JsonObject(mapOf("start" to JsonObject(emptyMap()))))
        assertEquals(ScreenId("home"), startOf(screensOf(contributed), broken))
    }

    @Test
    fun `the start is the screen the host names where there is one, else the first`() {
        val screens = screensOf(contributed)
        assertEquals(ScreenId("library"), startOf(screens, host(PagesHostProps(start = "library"))))
        assertEquals(ScreenId("home"), startOf(screens, host(PagesHostProps(start = "gone"))))
        assertEquals(ScreenId("home"), startOf(screens, host = null))
        assertNull(startOf(emptyList(), host(PagesHostProps(start = "home"))))
    }
}
