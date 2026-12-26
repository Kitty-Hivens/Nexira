package dev.hivens.ui.accounts

import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.PasswordSignIn
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.provider.api.AccountProvider
import dev.hivens.accounts.provider.api.AccountProviderApi
import dev.hivens.accounts.provider.api.AccountProviderContribution
import dev.hivens.accounts.provider.api.AuthCapabilities
import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.accounts.provider.api.GameTerms
import dev.hivens.accounts.provider.api.KeptSessions
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.accounts.sessions.api.GameSessions
import dev.hivens.accounts.sessions.api.SessionAnswer
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.libvault.SecretVault
import dev.hivens.libvault.VaultTier
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.NoServices
import dev.hivens.scope.LevelScope
import dev.hivens.scope.current
import dev.hivens.services.LevelServices
import dev.hivens.settings.page.api.SettingsSectionContribution
import dev.hivens.test.stopThenDelete
import dev.hivens.ui.HostKeys
import dev.hivens.ui.ModuleAppLevel
import dev.hivens.ui.host.LauncherHostAccess
import dev.hivens.ui.launcherServices
import dev.hivens.ui.moduleKeys
import dev.hivens.ui.testGraph
import dev.hivens.ui.uiCommandRegistry
import dev.hivens.ui.uiDataRegistry
import dev.hivens.ui.widgets.modules.CompiledModules
import dev.hivens.ui.widgets.modules.HostTakenContributions
import dev.hivens.ui.widgets.modules.WidgetModules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.seconds

/**
 * The launcher as it is shipped, with every sign-in provider taken out and one it has never heard of put in, and not
 * a thing changed beside that: the provider is offered, signs a person in, is kept, and a game is played as its account.
 *
 * Everything is reached the way the launcher reaches it: the interface by the keys, and the launch by [GameSessions].
 */
class ThirdProviderBuildTest {

    private object Third : AccountProviderContribution {
        override val id = "third.accounts"
        override val label = "third.name"
        override val provider = "third"
        override fun open(services: LevelServices, kept: KeptSessions) = AccountProvider(ThirdSignIn)
    }

    private object ThirdSignIn : AuthProvider {
        val terms = GameTerms(jvmArgs = listOf("-Dsessions.at=third.example"), launcherName = "third")
        override val id = "third"
        override val displayName = "Third"
        override val capabilities = AuthCapabilities(supports2FA = false)
        override val licensed = true
        override fun gameTerms() = terms
        override suspend fun login(username: String, password: String) =
            SessionData(playerName = username, uuid = "0123456789abcdef0123456789abcdef", accessToken = "third-token", cachedPassword = password)
    }

    private object ThirdModule : CompiledModule {
        override val id = "third"
        override val name = "third.name"
        override val requires = mapOf(AccountProviderApi.ID to AccountProviderApi.VERSION)
        override val contributions: List<ModuleContribution> = listOf(Third)
    }

    private class MemoryVault : SecretVault {
        private val kept = ConcurrentHashMap<String, ByteArray>()
        override val tier = VaultTier.Memory
        override val backend = "memory"
        override fun store(key: String, secret: ByteArray): Boolean = true.also { kept[key] = secret }
        override fun retrieve(key: String): ByteArray? = kept[key]
        override fun delete(key: String): Boolean = kept.remove(key) != null
        override fun contains(key: String): Boolean = key in kept
        override fun close() = Unit
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val dir = Files.createTempDirectory("third-provider-")

    @AfterTest
    fun tearDown() = stopThenDelete(scope, dir)

    private val withoutOurs = CompiledModules.filter { module -> module.contributions.none { it is AccountProviderContribution } }

    @Test
    fun `the settings have nothing of a provider that is not in the build`() {
        assertEquals(emptyList(), withoutOurs.flatMap { it.contributions }.filterIsInstance<SettingsSectionContribution>().map { it.id })
    }

    @Test
    fun `a provider compiled in is all a build needs to sign in and play`() =
        played(withoutOurs + ThirdModule, ModuleAppLevel.noJars())

    @Test
    fun `a provider from a jar is all a launcher needs to sign in and play`() =
        played(withoutOurs, ModuleAppLevel.noJars().copy(contributions = listOf(WidgetModules.Contributed(ThirdModule.id, "Third", Third))))

    private fun played(build: List<CompiledModule>, jars: WidgetModules.Snapshot) {
        val taken = HostTakenContributions(build, MutableStateFlow(jars), scope) { NoServices }
        val services = launcherServices(build, dir, jars = { jars }) { id -> taken.forModule(id, scope) }
        val keys = HostKeys(uiDataRegistry(), uiCommandRegistry(), services)
        moduleKeys(keys, compiled = build, jars = emptyList())
        val app: LevelScope = testGraph { graph ->
            single<ISettingsService> { MemorySettings() }
            single<SecretVault> { MemoryVault() }
            single {
                LevelScope.app(
                    keys.sources, keys.appServices(keys.services.host(graph.app, Dispatchers.Unconfined)), Dispatchers.Unconfined,
                    keys.commands, access = LauncherHostAccess,
                )
            }
        }.get()
        try {
            assertEquals(listOf(ProviderView("third", "Third", ProviderView.PASSWORD)), app.current(AccountKeys.Providers))

            val session = assertNotNull(app.find(AccountKeys.Session)).state
            assertNotNull(app.findCommand(AccountKeys.SignInPassword)).run(PasswordSignIn("third", "Steve", "secret", remember = true))
            val signedIn = runBlocking { withTimeout(5.seconds) { session.first { it is SessionState.SignedIn } } }
            assertEquals("Steve" to "third", assertIs<SessionState.SignedIn>(signedIn).session.let { it.name to it.providerKey })
            val accounts = assertNotNull(app.find(AccountKeys.Accounts)).state
            runBlocking { withTimeout(5.seconds) { accounts.first { all -> all?.map { it.providerKey } == listOf("third") } } }

            val sessions = assertNotNull(LauncherHostAccess.servicesOf(app)?.find(GameSessions::class))
            fun open(provider: String?) = runBlocking { withTimeout(5.seconds) { sessions.open(provider, "A pack") } }
            val named = assertIs<SessionAnswer.Ready>(open("third"))
            assertEquals("third-token" to ThirdSignIn.terms, named.session.accessToken to named.terms)
            assertIs<SessionAnswer.Ready>(open(null), "a pack that names nobody is played with a licence, which its accounts are")
            assertEquals(SessionAnswer.NoProvider, open("smartycraft"), "nobody stands in for a provider that is not there")
        } finally {
            keys.close()
        }
    }
}
