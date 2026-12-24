package dev.hivens.ui.host

import dev.hivens.window.api.WindowState
import dev.hivens.window.api.Window
import dev.hivens.toolkit.compose.FakeWindow
import dev.hivens.system.api.HostSystemKeys
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.unit.Density
import dev.hivens.catalogue.CatalogueModule
import dev.hivens.catalogue.OpenProjects
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.OpenProject
import dev.hivens.catalogue.api.ProjectSource
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.services.ContributedServices
import dev.hivens.services.get
import dev.hivens.ui.HostKeys
import dev.hivens.ui.moduleKeys
import dev.hivens.ui.settle
import dev.hivens.ui.testGraph
import dev.hivens.ui.uiCommandRegistry
import dev.hivens.ui.uiDataRegistry
import dev.hivens.ui.widgets.ChildLevel
import dev.hivens.scope.LocalScope
import dev.hivens.scope.LevelScope
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.services.ScopeLevel
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.jupiter.api.Tag

/**
 * Windows as the shells host them, drawn off screen: each registered with the host,
 * each with a level of its own that carries its state, its commands and what lives
 * per window. The main window and the console are drawn side by side, as the
 * desktop draws them. The OS windows around them need a display and are not here.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class HostedWindowTest {

    private class Opened(width: Int) : WindowBackend {
        override val window = FakeWindow(width, 600, focused = false)
        var closed = 0

        override fun raise() = Unit

        override fun close() {
            closed++
        }
    }

    /**
     * The launcher's own registries and per-window services under an app level, the way
     * the shell has them, with the catalogue module's keys brought in, whose project is
     * the one the rail of each window describes.
     */
    private fun launcherGraph(): LauncherGraph = testGraph { graph ->
        single {
            val keys = HostKeys(
                sources = uiDataRegistry(),
                commands = uiCommandRegistry(),
                services = ContributedServices(),
            )
            moduleKeys(keys, compiled = listOf(CatalogueModule), jars = emptyList())
            LevelScope.app(
                registry = keys.sources,
                services = keys.appServices(keys.services.host(graph.app, Dispatchers.Unconfined)),
                context  = Dispatchers.Unconfined,
                commands = keys.commands,
                access   = LauncherHostAccess,
            )
        }
    }

    private fun draw(launcherGraph: LauncherGraph, frames: Int = 4, content: @Composable () -> Unit): TestScene {
        val scene = TestScene(400, 300, density = Density(1f)) {
            HostGraph(launcherGraph) { CompositionLocalProvider(LocalScope provides launcherGraph.get<LevelScope>(), content = content) }
        }
        scene.settle(frames)
        return scene
    }

    /** What one window's widgets see. */
    private class Seen {
        var window: Window? = null
        var state: WindowState? = null
        var openProject: OpenProjects? = null
        var project: OpenProject? = null
        var level: LevelScope? = null
    }

    @Composable
    private fun Reader(seen: Seen) {
        seen.window = rememberScopedSource(HostSystemKeys.Window).valueOrNull()
        seen.state = seen.window?.state?.collectAsState()?.value
        seen.openProject = LocalScope.current?.launcherServices?.get<OpenProjects>()
        seen.project = rememberScopedSource(CatalogueKeys.OpenProject).valueOrNull()
        seen.level = LocalScope.current
    }

    @Test
    fun `each window's widgets read the state of their own window`() {
        val launcherGraph = launcherGraph()
        val registry = WindowRegistry()
        val main = Opened(width = 1000)
        val console = Opened(width = 640)
        val inMain = Seen()
        val inConsole = Seen()
        run {
            val scene = draw(launcherGraph) {
                HostedWindow(WindowId.Main, WindowOwner.Launcher, main, registry) { Reader(inMain) }
                HostedWindow(WindowId.Console, WindowOwner.Launcher, console, registry) { Reader(inConsole) }
            }
            try {
                assertEquals(1000, inMain.state?.width)
                assertEquals(640, inConsole.state?.width)

                main.window.resize(1200, 600)
                scene.settle(4)
                assertEquals(1200, inMain.state?.width)
                assertEquals(640, inConsole.state?.width, "the console's widgets never see the main window move")

                assertNotNull(inConsole.window).resize(700, 600)
                scene.settle(4)
                assertEquals(700, inConsole.state?.width)
                assertEquals(1200, inMain.state?.width, "what is asked of a window goes to the one it was asked in")

                assertEquals(listOf(WindowId.Main, WindowId.Console), registry.windows.value.map { it.id })
            } finally {
                scene.close()
            }
        }
        assertTrue(registry.windows.value.isEmpty(), "both windows left the registry with their composition")
    }

    @Test
    fun `two windows do not share the open project, the surface families or the navigation`() {
        val launcherGraph = launcherGraph()
        val registry = WindowRegistry()
        val inMain = Seen()
        val inConsole = Seen()
        run {
            val scene = draw(launcherGraph) {
                HostedWindow(WindowId.Main, WindowOwner.Launcher, Opened(1000), registry) { Reader(inMain) }
                HostedWindow(WindowId.Console, WindowOwner.Launcher, Opened(640), registry) { Reader(inConsole) }
            }
            try {
                val mainState = assertNotNull(inMain.openProject)
                assertNotSame(mainState, inConsole.openProject)
                assertSame(mainState, inMain.level?.launcherServices?.get<OpenProjects>(), "the window's widgets and its level agree")

                val page = Any()
                mainState.claim(page)
                mainState.publish(page, OpenProject(targetKey = "catalogue:sodium", title = "Sodium", slug = "sodium", source = ProjectSource.Catalogue))
                scene.settle(4)
                assertEquals("Sodium", inMain.project?.title)
                assertNull(inConsole.project, "the console's rail has no project open")

            } finally {
                scene.close()
            }
        }
    }

    @Test
    fun `a window the registry refuses has no host to hold anything against`() {
        val launcherGraph = launcherGraph()
        val registry = WindowRegistry(WindowPolicy.Single("one window"))
        var inMain: HostWindow? = null
        var inSecond: HostWindow? = HostWindow(WindowId("unset"), WindowOwner.Launcher, CompositionId("unset"), registry)
        run {
            val scene = draw(launcherGraph) {
                HostedWindow(WindowId.Main, WindowOwner.Launcher, Opened(1000), registry) { inMain = LocalHostWindow.current }
                HostedWindow(WindowId.Console, WindowOwner.Launcher, Opened(640), registry) { inSecond = LocalHostWindow.current }
            }
            try {
                assertEquals(WindowId.Main, inMain?.id)
                assertNull(inSecond, "refused, so its pickers run without a hold")
                assertEquals(listOf(WindowId.Main), registry.windows.value.map { it.id })
            } finally {
                scene.close()
            }
        }
    }

    /** Whoever draws the window, a widget on a page of the main window here, its level stands under its owner. */
    @Test
    fun `a window stands under its owner and not where it was opened from`() {
        val launcherGraph = launcherGraph()
        val registry = WindowRegistry()
        val inMain = Seen()
        val inPicker = Seen()
        val inConsole = Seen()
        var opener: LevelScope? = null
        run {
            val scene = draw(launcherGraph) {
                HostedWindow(WindowId.Main, WindowOwner.Launcher, Opened(1000), registry) {
                    Reader(inMain)
                    val main = assertNotNull(LocalHostWindow.current).composition
                    ChildLevel(ScopeLevel.Composition) {
                        opener = LocalScope.current
                        ChildLevel(ScopeLevel.Page) {
                            HostedWindow(WindowId("picker"), WindowOwner.Composition(main), Opened(500), registry) { Reader(inPicker) }
                            HostedWindow(WindowId.Console, WindowOwner.Launcher, Opened(640), registry) { Reader(inConsole) }
                        }
                    }
                }
            }
            try {
                val picker = assertNotNull(inPicker.level)
                val console = assertNotNull(inConsole.level)
                assertSame(opener, picker.parent, "the picker stands under the composition that opened it")
                assertNull(picker.nearest(ScopeLevel.Page), "and not under the page it was opened from")
                assertSame(launcherGraph.get<LevelScope>(), console.parent, "the console stands under the app")

                assertEquals(3, registry.windows.value.size, "none of them was refused")
                assertEquals(1000, inMain.state?.width)
                assertEquals(500, inPicker.state?.width)
                assertEquals(640, inConsole.state?.width)
                assertNotSame(inMain.openProject, inPicker.openProject)
            } finally {
                scene.close()
            }
        }
    }

    /**
     * The arrangement the desktop has: the main window and the console are two
     * windows of the application, siblings in its composition (see ShellHost). The
     * main window hidden to the tray stays composed. The main window's composition
     * going, as on a crash restart, takes what it owns and leaves the console.
     */
    @Test
    fun `the console is a sibling of the main window and outlives its composition, what the main window owned does not`() {
        val launcherGraph = launcherGraph()
        val registry = WindowRegistry()
        val console = Opened(640)
        val picker = Opened(500)
        var mainShown by mutableStateOf(true)
        var mainHost: HostWindow? = null
        run {
            val scene = draw(launcherGraph) {
                if (mainShown) {
                    HostedWindow(WindowId.Main, WindowOwner.Launcher, Opened(1000), registry) { mainHost = LocalHostWindow.current }
                }
                HostedWindow(WindowId.Console, WindowOwner.Launcher, console, registry) {}
            }
            try {
                val main = assertNotNull(mainHost)
                val opened = registry.register(WindowId("picker"), WindowOwner.Composition(main.composition), CompositionId("picker"), picker, CoroutineScope(Dispatchers.Unconfined))
                assertTrue(opened is Registration.Opened)

                mainShown = false
                scene.settle(4)

                assertEquals(listOf(WindowId.Console), registry.windows.value.map { it.id })
                assertEquals(1, picker.closed, "the picker went with the main window's composition")
                assertEquals(0, console.closed)
            } finally {
                scene.close()
            }
        }
    }
}
