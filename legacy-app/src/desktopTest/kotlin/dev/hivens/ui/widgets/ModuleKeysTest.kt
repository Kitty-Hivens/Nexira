package dev.hivens.ui.widgets

import dev.hivens.widget.api.widgets
import dev.hivens.ui.testGraph
import dev.hivens.ui.STANDING_ROOT
import dev.hivens.ui.documentOf
import dev.hivens.widget.api.LocalDocument
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import dev.hivens.accounts.AccountsModule
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.packs.PacksModule
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PacksApi
import dev.hivens.ui.HostKeys
import dev.hivens.background.api.BackgroundSettings
import dev.hivens.ui.host.LauncherHostAccess
import dev.hivens.ui.moduleKeys
import dev.hivens.ui.onEventThread
import dev.hivens.ui.settle
import dev.hivens.ui.uiCommandRegistry
import dev.hivens.ui.uiDataRegistry
import dev.hivens.services.ContributedServices
import dev.hivens.widget.api.LocalMisplacedWidget
import dev.hivens.widget.api.LocalScope
import dev.hivens.widget.api.LocalWidgetCommandRegistry
import dev.hivens.widget.api.LocalWidgetDataRegistry
import dev.hivens.widget.api.LocalWidgetRegistry
import dev.hivens.widget.api.SlotRenderer
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.api.flowSource
import dev.hivens.widget.api.rememberCommand
import dev.hivens.home.page.HomePageModule
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.SlotContent
import dev.hivens.widget.model.WidgetInstance
import dev.hivens.widget.model.WidgetKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import dev.hivens.pages.api.PagesKeys

/**
 * The document decides which modules bring their keys. One that does not name the
 * packs module leaves the pack keys absent, and the home page's widget that needs them
 * hands its place to the placeholder rather than drawing on nothing or throwing.
 */
@OptIn(ExperimentalComposeUiApi::class)
class ModuleKeysTest {

    private val packList = WidgetKind("home.new.packlist")

    private val graph = documentOf(SlotContent(widgets = listOf(WidgetInstance(kind = packList, instanceId = "one"))))

    private class Host(named: Set<String>) {
        val data = uiDataRegistry(
            activity         = MutableStateFlow(emptyList()),
            notifications    = MutableStateFlow(emptyList()),
            doNotDisturb     = MutableStateFlow(false),
            sslBypass        = flowSource(MutableStateFlow(false)),
            background       = MutableStateFlow(BackgroundSettings()),
        )
        val commands = uiCommandRegistry({}, {}, {})
        val keys = HostKeys(data, commands, ContributedServices()).also {
            moduleKeys(it, named, compiled = listOf(PacksModule, AccountsModule), jars = emptyList())
        }
        val app: WidgetScope = testGraph { graph ->
            single {
                WidgetScope.app(
                    data, keys.appServices(keys.services.host(graph.app, Dispatchers.Unconfined)), Dispatchers.Unconfined,
                    commands, access = LauncherHostAccess,
                )
            }

        }.get()
    }

    /** What the placeholder was handed for the pack list, or null where the pack list drew itself. */
    private fun placed(host: Host): List<String>? {
        var placed: List<String>? = null
        var stop: ((String) -> Unit)? = null
        onEventThread {
            val scene = ImageComposeScene(200, 200, density = Density(1f)) {
                CompositionLocalProvider(
                    LocalWidgetDataRegistry provides host.data,
                    LocalWidgetCommandRegistry provides host.commands,
                    LocalScope provides host.app,
                    LocalDocument provides graph,
                    LocalWidgetRegistry provides HomePageModule.widgets,
                    LocalMisplacedWidget provides { descriptor, _, missing -> if (descriptor.kind == packList) placed = missing },
                ) {
                    ChildLevel(ScopeLevel.Window) {
                        ChildLevel(ScopeLevel.Composition) {
                            SlotRenderer(STANDING_ROOT)
                            // The plain app read, which a module widget might use.
                            stop = rememberCommand(PackKeys.StopPack)
                        }
                    }
                }
            }
            try {
                scene.settle(4)
            } finally {
                scene.close()
            }
        }
        // Fired where nothing answers it, it does nothing and says so in the log.
        assertNotNull(stop).invoke("p1")
        return placed
    }

    @Test
    fun `without the packs module named, the pack list stands misplaced for want of the pack keys`() {
        val host = Host(named = emptySet())
        listOf(PackKeys.LIBRARY_ID, PackKeys.LAUNCH_PACK_ID).forEach { assertNull(host.app.declarationOf(it), "$it came in unnamed") }
        val missing = assertNotNull(placed(host), "the pack list drew without its keys")
        assertTrue(PackKeys.LIBRARY_ID in missing && PackKeys.LAUNCH_PACK_ID in missing, "missing: $missing")
    }

    @Test
    fun `with the packs module named and not the accounts module, the pack list needs no session`() {
        val host = Host(named = setOf(PacksApi.ID))
        assertNull(host.app.declarationOf(AccountKeys.SESSION_ID), "the session came in unnamed")
        val missing = assertNotNull(placed(host))
        assertEquals(listOf(PagesKeys.Show.id), missing, "the packs show without anybody signed in, and only the history is wanting")
    }

    @Test
    fun `with the packs and accounts modules named, only the history the page provides is wanting`() {
        val missing = assertNotNull(placed(Host(named = setOf(PacksApi.ID, AccountsApi.ID))))
        assertEquals(listOf(PagesKeys.Show.id), missing, "the pack and session keys answer, and nothing put the history over the composition")
    }
}
