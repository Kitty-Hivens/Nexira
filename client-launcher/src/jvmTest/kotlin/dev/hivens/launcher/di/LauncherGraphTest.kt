package dev.hivens.launcher.di

import dev.hivens.auth.AccountStore
import dev.hivens.auth.AuthProviderRegistry
import dev.hivens.core.api.interfaces.ICredentialStore
import dev.hivens.core.api.interfaces.IJavaManager
import dev.hivens.core.api.interfaces.ILauncherService
import dev.hivens.core.api.interfaces.IPackRepository
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.update.PackUpdater
import dev.hivens.launcher.CrashReporter
import dev.hivens.launcher.PackInstallService
import dev.hivens.launcher.bootstrap.LauncherBootstrap
import dev.hivens.launcher.launch.LauncherController
import dev.hivens.launcher.platform.PlatformPaths
import dev.hivens.services.HostApi
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

/**
 * The assembled graph, the way the entry points start it: through the bootstrap's own
 * last step.
 *
 * The per-part tests prove a part resolves with stand-ins for everything around it.
 * None of them proves that the parts, put together, leave nothing undeclared, and
 * that is the property that breaks when a declaration moves from one part to
 * another. So this declares the lot, with the paths pointed at a temporary directory,
 * and asks for the things the application is entered through.
 */
@OptIn(HostApi::class)
class LauncherGraphTest {

    private lateinit var dir: Path
    private lateinit var graph: LauncherGraph

    @BeforeTest
    fun start() {
        dir = Files.createTempDirectory("nexira-graph")
        val paths = PlatformPaths(
            osName = "Linux",
            home = dir,
            bootstrapDataDir = { null },
            env = { if (it == "NEXIRA_DATA_DIR") dir.toString() else null },
        )
        val boot = LauncherBootstrap.finishBoot(
            LauncherBootstrap.Core(paths, CrashReporter(paths)),
            { graph ->
                // The real declarations resolve the per-user paths of the machine
                // the test runs on; these stand in for them.
                graph.services.standIn(PlatformPaths::class, paths)
                graph.services.standIn(Path::class, paths.dataDir)
            },
        )
        graph = boot.graph
    }

    @AfterTest
    fun stop() {
        val _ = runCatching { graph.get<IPackRepository>().let { (it as? AutoCloseable)?.close() } }
        graph.close()
        dir.toFile().deleteRecursively()
    }

    @Test
    fun `the entry points of the launcher resolve`() {
        assertNotNull(graph.get<ISettingsService>())
        assertNotNull(graph.get<ILauncherService>())
        assertNotNull(graph.get<LauncherController>())
        assertNotNull(graph.get<IJavaManager>())
        assertNotNull(graph.get<PackUpdater>())
        assertNotNull(graph.get<PackInstallService>())
        assertNotNull(graph.get<AuthProviderRegistry>())
    }

    @Test
    fun `the account store is the host's alone until the host offers it`() {
        // A module would read it only where the host offers it under the API it declared,
        // and this graph holds the account store and the session tokens.
        assertNotNull(graph.get<AccountStore>())
        assertNull(graph.services.viewOf(graph.app, "a.module").find(AccountStore::class), "a module reached the account store unasked")
    }

    @Test
    fun `every service declared can be made`() {
        // A maker that asks for a type nothing declares fails here rather than when the launcher first reads it.
        graph.services.declaredLevels().filterValues { it == dev.hivens.widget.model.ScopeLevel.App }.keys.forEach { type ->
            assertNotNull(graph.app.hostServices.find(type), "${type.qualifiedName} could not be made")
        }
    }

    @Test
    fun `the account store and the credential store are one object`() {
        // Two instances would mean a login saved through one is invisible to the other.
        assertSame(graph.get<AccountStore>(), graph.get<ICredentialStore>())
    }
}
