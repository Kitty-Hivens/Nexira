package dev.hivens.ui.widgets.modules

import dev.hivens.ui.testGraph
import dev.hivens.ui.launcherServices
import dev.hivens.accounts.AccountStore
import dev.hivens.accounts.AccountsModule
import dev.hivens.accounts.SessionStore
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.host.LauncherHostAccess
import dev.hivens.scope.hostServices
import dev.hivens.accounts.api.AccountAppearances
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountsApi
import dev.hivens.accounts.provider.api.AccountProviderApi
import dev.hivens.accounts.sessions.api.AccountSessionsApi
import dev.hivens.accounts.api.SessionState
import dev.hivens.libvault.SecretVault
import dev.hivens.libvault.VaultTier
import dev.hivens.module.api.HostGates
import dev.hivens.packs.PacksModule
import dev.hivens.packs.api.PacksApi
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.HostKeys
import dev.hivens.ui.JarKeys
import dev.hivens.ui.accounts.MemoryAccounts
import dev.hivens.ui.accounts.accountsEngineStandIns
import dev.hivens.ui.followModuleReloads
import dev.hivens.ui.jarKeysOf
import dev.hivens.ui.moduleKeys
import dev.hivens.ui.uiCommandRegistry
import dev.hivens.ui.uiDataRegistry
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.LevelScope
import dev.hivens.scope.current
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.widget.generated.GeneratedWidgetRegistry
import dev.hivens.services.ScopeLevel
import dev.hivens.scope.SourceKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * Jar modules bring keys the way the launcher brings them in: a jar switched on in
 * the module list counts as declared, a jar read again answers with its new code, a
 * jar switched off leaves its keys missing, and a jar whose own code throws while
 * declaring is switched off the way one that crashed the interface is.
 */
class JarModuleKeysTest {

    private lateinit var tmp: Path
    private lateinit var folder: Path
    private lateinit var scope: CoroutineScope
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val fixtureJar: Path = Path.of(requireNotNull(System.getProperty("nexira.test.fixtureModuleJar")))
    private val consumerJar: Path = Path.of(requireNotNull(System.getProperty("nexira.test.packsConsumerJar")))

    private val greeting = SourceKey<String>("fixture.greeting")
    private val contextLoaders = SourceKey<Map<String, String?>>("fixture.contextLoaders")
    private val shelf = "packs-consumer.shelf"

    @BeforeTest
    fun setUp() {
        tmp = Files.createTempDirectory("jar-module-keys-test-")
        folder = tmp.resolve("widgets").createDirectories()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    }

    private val opened = OpenedModules()

    @AfterTest
    fun tearDown() = stopThenDelete(scope, tmp, settle = opened::closeAll)

    private fun modules() = WidgetModules(
        directory = folder,
        stateFile = tmp.resolve("widget-modules.json"),
        json      = json,
        builtIn   = GeneratedWidgetRegistry,
        scope     = scope,
        host      = opened.keptBy(DesktopWidgetModuleHost(folder, shadowDir = tmp.resolve("shadow"), offered = offeredApis())),
    )

    /** The host's keys with the modules [modules] has on, as the launcher builds them at a start. */
    private fun keys(modules: WidgetModules): HostKeys {
        val data = uiDataRegistry()
        return HostKeys(data, uiCommandRegistry(), launcherServices(listOf(PacksModule), jars = { modules.state.value })).also {
            moduleKeys(it, compiled = listOf(PacksModule), jars = jarKeysOf(modules), onCrash = modules::switchOffAfterCrash)
        }
    }

    private fun app(keys: HostKeys): LevelScope = testGraph { graph ->
        single { LevelScope.app(keys.sources, keys.appServices(keys.services.host(graph.app, Dispatchers.Unconfined)), Dispatchers.Unconfined, keys.commands) }

    }.get()

    private fun awaitTrue(what: String, check: () -> Boolean) {
        val until = System.nanoTime() + 5_000_000_000L
        while (!check()) {
            if (System.nanoTime() > until) throw AssertionError("$what never happened")
            Thread.sleep(10)
        }
    }

    @Test
    fun `a jar switched on brings its keys, and switched off it brings none`() {
        consumerJar.copyTo(folder.resolve("packs-consumer.jar"))
        val modules = modules()
        assertNotNull(keys(modules).sources.declarationOf(shelf), "the shelf keys of a jar that is on are in")

        modules.setEnabled("packs-consumer", enabled = false)
        assertNull(keys(modules).sources.declarationOf(shelf), "a jar switched off brings nothing at the next start")
    }

    @Test
    fun `a jar read again answers with its new code, and one switched off leaves its keys missing`() {
        fixtureJar.copyTo(folder.resolve("fixture.jar"))
        val modules = modules()
        val keys = keys(modules)
        val app = app(keys)
        followModuleReloads(modules.state, keys, app, scope)
        val before = assertNotNull(app.find(greeting))
        assertEquals("hello from the jar", before.state.value)

        modules.reload()
        awaitTrue("the old source dropped") { app.find(greeting) !== before }
        val after = assertNotNull(app.find(greeting))
        assertEquals("hello from the jar", after.state.value)
        assertTrue(after !== before, "made again by the new load, not kept from the closed one")

        modules.setEnabled("fixture", enabled = false)
        awaitTrue("the key gone with the module") { app.current(greeting) == null }
    }

    @Test
    fun `a jar's declaration and factories run with its own loader as the thread's context class loader`() {
        fixtureJar.copyTo(folder.resolve("fixture.jar"))
        val app = app(keys(modules()))
        val before = Thread.currentThread().contextClassLoader

        val seen = assertNotNull(app.find(contextLoaders)).state.value

        assertEquals(mapOf("load" to "widget-module:fixture", "declare" to "widget-module:fixture", "factory" to "widget-module:fixture"), seen)
        assertSame(before, Thread.currentThread().contextClassLoader, "the thread's own context class loader was not put back")
    }

    @Test
    fun `a jar whose own code throws while declaring is switched off and told, not crashing the host`() {
        val crashed = CopyOnWriteArrayList<Pair<String, Throwable>>()
        val broken = object : KeyContribution {
            override val id = "broken.keys"
            override val label = "Broken"
            override fun declare(keys: ModuleKeys) = TODO("written later")
        }
        val data = uiDataRegistry()
        val keys = HostKeys(data, uiCommandRegistry(), launcherServices(emptyList()))
        moduleKeys(keys, compiled = emptyList(), jars = listOf(JarKeys("broken", "Broken", "broken.keys") { broken })) { id, cause ->
            crashed += id to cause
        }
        assertEquals("broken", crashed.single().first)
        assertIs<NotImplementedError>(crashed.single().second)
    }

    /**
     * Everything that holds a token or the cached password, by name, the way a jar
     * that cannot compile against them would look them up. The accounts module's own
     * services are among them: each stands on the credential store.
     */
    private val secrets = listOf(
        "dev.hivens.accounts.SessionStore",
        "dev.hivens.accounts.sessions.api.LaunchSessions",
        "dev.hivens.accounts.AccountDirectory",
        "dev.hivens.accounts.SignIns",
        "dev.hivens.accounts.LaunchSignIn",
        "dev.hivens.accounts.SkinUploads",
        "dev.hivens.accounts.sessions.api.GameSessions",
        "dev.hivens.accounts.AccountStore",
        "dev.hivens.accounts.AuthProviderRegistry",
        "dev.hivens.accounts.SessionRenewals",
        "dev.hivens.libvault.SecretVault",
    ).map { Class.forName(it).kotlin }

    private object EmptyVault : SecretVault {
        override val tier = VaultTier.Memory
        override val backend = "none"
        override fun store(key: String, secret: ByteArray): Boolean = false
        override fun retrieve(key: String): ByteArray? = null
        override fun delete(key: String): Boolean = false
        override fun contains(key: String): Boolean = false
        override fun close() = Unit
    }

    /** The service a prying jar declares, so its maker runs. */
    private class Pry

    /** This level and every one above it. */
    private fun LevelScope.parentsAndSelf(): List<LevelScope> = generateSequence(this) { it.parent }.toList()

    /** The jar names everything it may of the accounts and the packs, and is handed nothing of it that carries a secret. */
    @Test
    fun `a jar module reaches neither the session with its tokens nor anything that holds one, and reads only the session view`() {
        val dependsOn = setOf(AccountsApi.ID, AccountProviderApi.ID, AccountSessionsApi.ID, PacksApi.ID)
        assertFalse(HostGates.SECRETS in offeredApis(), "a jar that asks for the secrets themselves is refused before it runs")
        val reached = CopyOnWriteArrayList<String>()
        val view = SourceKey<SessionState?>("prying.view")
        var appearances: AccountAppearances? = null
        val prying = object : KeyContribution {
            override val id = "prying.keys"
            override val label = "Prying"
            override fun declare(keys: ModuleKeys) {
                keys.service(ScopeLevel.App) { context ->
                    secrets.forEach { type ->
                        if (context.services.find(type) != null) reached += "maker: ${type.simpleName}"
                    }
                    Pry()
                }
                keys.source(view) { app ->
                    // Made here, so its maker looks too.
                    assertNotNull(app.services.find(Pry::class))
                    appearances = app.services.find(AccountAppearances::class)
                    secrets.forEach { type ->
                        if (app.services.find(type) != null) reached += "factory: ${type.simpleName}"
                        if (app.hostServices.find(type) != null) reached += "factory host view: ${type.simpleName}"
                    }
                    flowSource(MutableStateFlow(app.find(AccountKeys.Session)?.state?.value))
                }
            }
        }
        val data = uiDataRegistry()
        val compiled = listOf(AccountsModule, PacksModule)
        val services = launcherServices(compiled, jars = { ModuleAppLevel.noJars().copy(dependsOn = mapOf("prying" to dependsOn)) })
            .apply { standIn(AccountStore::class, MemoryAccounts()) }
        val keys = HostKeys(data, uiCommandRegistry(), services)
        moduleKeys(
            keys     = keys,
            compiled = compiled,
            jars     = listOf(JarKeys("prying", "Prying", "prying.keys") { prying }),
        )
        val app: LevelScope = testGraph { graph ->
            accountsEngineStandIns(Files.createTempDirectory("jar-module-keys"))
            single<SecretVault> { EmptyVault }
            single {
                LevelScope.app(
                    keys.sources, keys.appServices(keys.services.host(graph.app, Dispatchers.Unconfined)), Dispatchers.Unconfined,
                    keys.commands, access = LauncherHostAccess,
                )
            }

        }.get()
        try {
            val page = app.child(ScopeLevel.Window).child(ScopeLevel.Composition).child(ScopeLevel.Page)
            assertNotNull(page.current(view), "the jar reads the session as a view")
            assertNotNull(appearances, "what the accounts offer whoever depends on them reaches the jar, so the rest is held back and not missing")
            assertEquals(emptyList(), reached.toList(), "a jar reached what holds a secret")
            // What a widget holds is a level, and every way the API offers from a level:
            // its services, and the host view a widget may opt in to and is handed none of.
            val widgetReached = (page.parentsAndSelf()).flatMap { level ->
                secrets.filter { level.services.find(it) != null || level.hostServices.find(it) != null }.map { "${level.level}: ${it.simpleName}" }
            }
            assertEquals(emptyList(), widgetReached, "a widget reached what holds a secret")
            assertNotNull(LauncherHostAccess.servicesOf(app)?.find(SessionStore::class), "the host still reaches the session it trusts the accounts module with")
        } finally {
            keys.close()
        }
    }
}
