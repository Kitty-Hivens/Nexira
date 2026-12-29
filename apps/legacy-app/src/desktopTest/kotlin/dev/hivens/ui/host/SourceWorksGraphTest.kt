package dev.hivens.ui.host

import dev.hivens.notices.api.NoticesKeys
import dev.hivens.launcher.di.LauncherGraph
import dev.hivens.catalogue.api.CatalogueKeys
import dev.hivens.catalogue.api.SourceAbility
import dev.hivens.pack.apply.ApplyJournal
import dev.hivens.pack.apply.PendingApply
import dev.hivens.packs.PackInstallService
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackRepository
import dev.hivens.pack.store.xodus.XodusPackRepository
import dev.hivens.packs.api.PackOrigin
import dev.hivens.launcher.bootstrap.LauncherBootstrap
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.launcher.sources.EngineSources
import dev.hivens.packs.api.SourceOperation
import dev.hivens.packs.sources.SourceStatus
import dev.hivens.packs.sources.SourceWorks
import dev.hivens.packs.api.operations
import dev.hivens.ui.uiCore
import dev.hivens.ui.widgets.modules.NoWidgetModuleHost
import dev.hivens.scope.LevelScope
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.seconds

/**
 * The sources as the launcher's own services hand them to the packs module: the engine's
 * services and the interface's, declared through the bootstrap's last step with the paths in
 * a temporary directory and the standard document. Once the app level is made, every compiled
 * source the build carries is loaded with the work its module brings, which is what the
 * startup auto-update and every pack screen read. The first read of the packs is what sets
 * going the recovery and the notices.
 */
class SourceWorksGraphTest {
    private lateinit var dir: Path
    private lateinit var graph: LauncherGraph

    @BeforeTest
    fun start() {
        dir = Files.createTempDirectory("nexira-sources-graph")
        val paths = PlatformPaths(dir)
        graph = LauncherBootstrap.finishBoot(
            LauncherBootstrap.Core(paths),
            { graph ->
                // The real declarations resolve the per-user paths of the machine the
                // test runs on, and these stand in for them.
                graph.services.standIn(PlatformPaths::class, paths)
                graph.services.standIn(Path::class, paths.dataDir)
                graph.services.standIn(PackRepository::class, XodusPackRepository(paths.dataDir))
                uiCore(graph, builtIn = GeneratedWidgetRegistry, moduleHost = { _, _ -> NoWidgetModuleHost })
            },
        ).graph
    }

    @AfterTest
    fun stop() {
        val _ = runCatching { graph.get<PackRepository>().let { (it as? AutoCloseable)?.close() } }
        graph.close()
        dir.toFile().deleteRecursively()
    }

    @Test
    fun `once the app level is made the packs module finds the compiled sources loaded with their work`() {
        val app = graph.get<LevelScope>()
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

    @Test
    fun `the first read of the packs recovers an interrupted update and tells how an install ended`() {
        val journal = graph.get<ApplyJournal>()
        journal.begin(PendingApply("gone", "gone", "no-such-snapshot", "1", "2", emptyList(), 0L))
        val app = graph.get<LevelScope>()
        assertEquals(1, journal.listPending().size, "nothing runs before the packs are read")

        assertNotNull(app.find(PackKeys.Library))
        awaitTrue("the marker of the interrupted update cleared") { journal.listPending().isEmpty() }

        val _ = graph.get<PackInstallService>().run(key = "create:a", title = "Create") { _, _ -> throw IOException("disk full") }
        val center = assertNotNull(app.find(NoticesKeys.Board)).state.value
        awaitTrue("the failed install told") { center.groups.value.any { it.sourceKey == "install:create:a" } }
        assertEquals("disk full", center.groups.value.single { it.sourceKey == "install:create:a" }.latest.body)
    }

    private fun awaitTrue(what: String, check: () -> Boolean) {
        val until = System.nanoTime() + 10.seconds.inWholeNanoseconds
        while (!check()) {
            if (System.nanoTime() > until) throw AssertionError("$what never happened")
            Thread.sleep(10)
        }
    }
}
