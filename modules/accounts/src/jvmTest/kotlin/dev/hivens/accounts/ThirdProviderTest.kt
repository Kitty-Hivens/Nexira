package dev.hivens.accounts

import dev.hivens.accounts.api.PasswordSignIn
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SkinUpload
import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.accounts.api.AccountAppearance
import dev.hivens.accounts.api.AccountAppearances
import dev.hivens.accounts.api.AccountName
import dev.hivens.accounts.provider.api.AccountProvider
import dev.hivens.accounts.provider.api.AccountProviderContribution
import dev.hivens.accounts.provider.api.AuthProvider
import dev.hivens.accounts.provider.api.GameTerms
import dev.hivens.accounts.provider.api.KeptSessions
import dev.hivens.accounts.sessions.api.SessionAnswer
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.accounts.provider.api.SkinUploader
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.TakenContribution
import dev.hivens.services.LevelServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/**
 * A build with neither of the providers the launcher ships and one nobody here has heard of: it is listed, signed in with,
 * played as and dressed by what its module brings and nothing else.
 */
class ThirdProviderTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = scope.cancel()

    private val terms = GameTerms(jvmArgs = listOf("-Dsessions.at=third.example"), launcherName = "third")

    private inner class Third(
        override val provider: String = "third",
        override val rank: Int = 5,
        private val calledItself: String = provider,
        private val opens: Boolean = true,
    ) : AccountProviderContribution {
        override val id = "$provider.accounts"
        override val label = "Third"
        private val scripted = ScriptedProvider(calledItself, secondFactor = false).also { one -> repeat(4) { one.logins.add(steve) } }
        val auth = object : AuthProvider by scripted {
            override val displayName = "Third"
            override val licensed = true
            override fun gameTerms() = terms
        }
        var asked = 0
        var kept: KeptSessions? = null
        val dressed = mutableListOf<String>()

        override fun open(services: LevelServices, kept: KeptSessions): AccountProvider? {
            asked++
            this.kept = kept
            if (!opens) return null
            return AccountProvider(
                auth,
                appearances = object : AccountAppearances {
                    override suspend fun of(account: AccountName, again: Boolean) = AccountAppearance(skinUrl = "https://third.example/${account.name}")
                },
                skins = object : SkinUploader {
                    override suspend fun upload(path: String, cape: Boolean, slim: Boolean, session: SessionData): SkinUploadStatus {
                        dressed += "${session.playerName} in $path"
                        return SkinUploadStatus.Done
                    }
                },
            )
        }
    }

    private val steve = SessionData(playerName = "Steve", uuid = "u", accessToken = "third-token")

    private fun taken(vararg brought: Pair<String, AccountProviderContribution>): MutableStateFlow<List<TakenContribution<ModuleContribution>>> =
        MutableStateFlow(brought.map { (module, item) -> TakenContribution(module, item) })

    private fun <T> await(flow: StateFlow<T>, predicate: (T) -> Boolean): T = runBlocking { withTimeout(5.seconds) { flow.first(predicate) } }

    @Test
    fun `a provider nobody here knows is listed, signed in with, played as and dressed`() = runBlocking {
        val third = Third()
        val store = MemoryAccounts().apply { preferredFallback = listOf("third") }
        val shelf = AccountShelf(taken("a.module" to third), store::loadSession)
        val registry = AuthProviderRegistry(shelf::providers)

        assertEquals(listOf(ProviderView("third", "Third", ProviderView.PASSWORD, licensed = true)), providersOf(registry))

        val settings = MemorySettings()
        val directory = AccountDirectory(store, settings, { _, write -> write() }, scope)
        val session = SessionStore(store, settings, registry, SessionRenewals(registry), RecordingTroubles(), scope, directory::refresh)
        val signIns = SignIns(registry, store, settings, session, directory, scope)
        await(session.state) { it !is SessionState.Resolving }
        signIns.password(PasswordSignIn("third", "Steve", "secret", remember = true))
        assertEquals("third", assertIs<SessionState.SignedIn>(await(session.state) { it is SessionState.SignedIn }).session.providerKey)

        store.byProvider["third"] = steve.copy(cachedPassword = "secret")
        val launch = LaunchSignIn(store, registry, SessionRenewals(registry), session::signedIn)
        val played = assertIs<SessionAnswer.Ready>(launch.open("third", "A pack"))
        assertEquals("third-token", played.session.accessToken)
        assertEquals(terms, played.terms)
        assertEquals(terms, assertIs<SessionAnswer.Ready>(launch.open(null, "A pack that names nobody")).terms, "its account is a licence")
        assertEquals(SessionAnswer.NoProvider, launch.open("smartycraft", "A pack of another service"))

        assertEquals("https://third.example/Steve", registry.of(AccountName("third", "Steve")).skinUrl)
        val uploads = SkinUploads(registry::skinsOf, store, { null }, scope)
        uploads.upload(SkinUpload("third", "skin.png"))
        assertEquals(SkinUploadStatus.Done, await(uploads.uploads) { it["third"]?.status == SkinUploadStatus.Done }["third"]?.status)
        assertEquals(listOf("Steve in skin.png"), third.dressed)
    }

    @Test
    fun `a provider reads the stored sessions of its own accounts and is opened once`() {
        val third = Third()
        val asked = mutableListOf<String>()
        val shelf = AccountShelf(taken("a.module" to third), { provider, id -> asked += "$provider/$id"; null })

        assertEquals(1, shelf.providers().size)
        assertEquals(1, shelf.providers().size)
        assertEquals(1, third.asked)
        assertNull(third.kept?.of("u"))
        assertEquals(listOf("third/u"), asked)
    }

    @Test
    fun `the first of two wins, one compiled in keeps its id, and one that is not what it says or opens nothing is left out`() {
        fun left(shelf: AccountShelf) = shelf.providers().map { it.auth.id }
        val first = Third()
        val own = Third()

        val both = taken("a" to first, "b" to Third())
        val shelf = AccountShelf(both, { _, _ -> null })
        assertTrue(shelf.providers().single().auth === first.auth)

        both.value = both.value.drop(1)
        assertEquals(listOf("third"), left(shelf), "the second takes over once the first is gone")

        assertEquals(emptyList(), left(AccountShelf(taken("a.jar" to Third()), { _, _ -> null }, compiledIn = taken("own" to own).value)))
        assertEquals(listOf("other"), left(AccountShelf(taken("a" to Third(calledItself = "x"), "b" to Third("closed", opens = false), "c" to Third("other")), { _, _ -> null })))
    }
}
