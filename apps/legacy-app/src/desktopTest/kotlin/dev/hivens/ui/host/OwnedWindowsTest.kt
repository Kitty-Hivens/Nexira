package dev.hivens.ui.host

import dev.hivens.ui.testGraph
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import dev.hivens.ui.ProvideComposition
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.ui.navigation.LauncherConfigs
import dev.hivens.ui.onEventThread
import dev.hivens.ui.settle
import dev.hivens.ui.widgets.ChildLevel
import dev.hivens.widget.api.CompositionKeys
import dev.hivens.scope.LocalScope
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.LevelScope
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.CompositionName
import dev.hivens.widget.model.ConfigId
import dev.hivens.widget.model.Document
import dev.hivens.services.ScopeLevel
import dev.hivens.widget.model.StandardDocument
import kotlinx.coroutines.Dispatchers
import java.nio.file.Path
import java.util.UUID
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import org.junit.jupiter.api.Tag

/**
 * The windows a composition owns, as the widgets drawn in it see them: which are open, and the commands that open and
 * close them, each composition with its own, gone when it goes.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class OwnedWindowsTest {

    private val graph = testGraph { graph ->
        single<Document> { StandardDocument.load() }
        // Nobody here edits, so the person's own file is never written and never there.
        single { DocumentStore(Path.of(System.getProperty("java.io.tmpdir"), "owned-windows-${UUID.randomUUID()}", "interface.json"), { get<Document>() }) }
        single { LevelScope.app(SourceRegistry(), graph.app, Dispatchers.Unconfined) }

    }

    @AfterTest
    fun tearDown() = graph.close()

    private val console = LauncherConfigs.ConsoleComposition

    private class Seen {
        var open: Set<CompositionName>? = null
        var show: ((CompositionName) -> Unit)? = null
        var close: ((CompositionName) -> Unit)? = null
    }

    @Test
    fun `a composition opens and closes its own windows, and two compositions keep theirs apart`() {
        val first = Seen()
        val second = Seen()
        var drawn by mutableStateOf(true)
        onEventThread {
            val scene = ImageComposeScene(100, 100, density = Density(1f)) {
                HostGraph(graph) {
                    CompositionLocalProvider(LocalScope provides graph.get<LevelScope>()) {
                        listOf(first, second).forEach { seen ->
                            if (seen === second || drawn) {
                                ChildLevel(ScopeLevel.Composition) {
                                    ProvideComposition(ConfigId("main")) {
                                        seen.open = rememberScopedSource(CompositionKeys.Windows).valueOrNull()
                                        seen.show = rememberScopedCommand(CompositionKeys.ShowWindow)
                                        seen.close = rememberScopedCommand(CompositionKeys.CloseWindow)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            fun next() {
                Snapshot.sendApplyNotifications()
                scene.settle(4)
            }
            try {
                scene.settle(4)
                assertEquals(emptySet(), first.open)
                assertNotNull(first.show).invoke(console)
                next()
                assertEquals(setOf(console), first.open)
                assertEquals(emptySet(), second.open, "the other composition's windows are its own")

                assertNotNull(first.show).invoke(LauncherConfigs.Composition)
                assertNotNull(first.show).invoke(CompositionName("nowhere"))
                next()
                assertEquals(setOf(console), first.open, "nor the start composition, nor one the document lacks")

                assertNotNull(first.close).invoke(console)
                next()
                assertEquals(emptySet(), first.open)

                assertNotNull(second.show).invoke(console)
                drawn = false
                next()
                assertEquals(setOf(console), second.open, "one composition going takes nothing of another's")
            } finally {
                scene.close()
            }
        }
    }
}
