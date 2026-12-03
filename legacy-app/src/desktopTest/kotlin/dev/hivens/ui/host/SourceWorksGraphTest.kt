package dev.hivens.ui.host

import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.SourceAbility
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.data.PackOrigin
import dev.hivens.launcher.CrashReporter
import dev.hivens.launcher.bootstrap.LauncherBootstrap
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launcher.sources.EngineSources
import dev.hivens.launcher.sources.SourceOperation
import dev.hivens.launcher.sources.SourceStatus
import dev.hivens.launcher.sources.SourceWorks
import dev.hivens.launcher.sources.operations
import dev.hivens.ui.uiCore
import dev.hivens.ui.widgets.modules.NoWidgetModuleHost
import dev.hivens.widget.api.WidgetScope
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

/**
 * The sources as the launcher's own services hand them to the engine: the engine's services
 * and the interface's, declared through the bootstrap's last step with the paths in a
 * temporary directory and the standard document. Once the app level is made, every compiled
 * source the document names is loaded for the engine with the work its module brings, which
 * is what the startup auto-update and every pack screen read.
 */
class SourceWorksGraphTest {
    private lateinit var dir: Path
    private lateinit var graph: LauncherGraph

    @BeforeTest
    fun start() {
        dir = Files.createTempDirectory("nexira-sources-graph")
        val paths = PlatformPaths(
            osName = "Linux",
            home = dir,
            bootstrapDataDir = { null },
            env = { if (it == "NEXIRA_DATA_DIR") dir.toString() else null },
        )
        graph = LauncherBootstrap.finishBoot(
            LauncherBootstrap.Core(paths, CrashReporter(paths)),
            { graph ->
                // The real declarations resolve the per-user paths of the machine the
                // test runs on, and these stand in for them.
                graph.services.standIn(PlatformPaths::class, paths)
                graph.services.standIn(Path::class, paths.dataDir)
                uiCore(graph, builtIn = GeneratedWidgetRegistry, moduleHost = { _, _ -> NoWidgetModuleHost })
            },
        ).graph
    }

    @AfterTest
    fun stop() {
        val _ = runCatching { graph.get<IPackRepository>().let { (it as? AutoCloseable)?.close() } }
        graph.close()
        dir.toFile().deleteRecursively()
    }

    @Test
    fun `once the app level is made the engine finds the compiled sources loaded with their work`() {
        val app = graph.get<WidgetScope>()
        val works = graph.get<SourceWorks>()

        val mirror = assertIs<SourceStatus.Loaded>(works.status(EngineSources.Mirror)).work
        assertEquals(setOf(SourceOperation.Install, SourceOperation.Update, SourceOperation.Reattach, SourceOperation.Repair), mirror.operations)
        val modrinth = assertIs<SourceStatus.Loaded>(works.status(EngineSources.Modrinth)).work
        assertEquals(setOf(SourceOperation.Install, SourceOperation.Update, SourceOperation.Reattach), modrinth.operations)
        assertEquals(SourceStatus.Missing(PackOrigin("Curseforge")), works.status(PackOrigin("Curseforge")))

        val listed = assertNotNull(app.find(CatalogueKeys.Sources)).state.value.associate { it.id to it.abilities }
        assertEquals(setOf(SourceAbility.Install, SourceAbility.Update, SourceAbility.Reattach, SourceAbility.Repair), listed[EngineSources.Mirror.id])
        assertEquals(setOf(SourceAbility.Install, SourceAbility.Update, SourceAbility.Reattach), listed[EngineSources.Modrinth.id])
    }
}
