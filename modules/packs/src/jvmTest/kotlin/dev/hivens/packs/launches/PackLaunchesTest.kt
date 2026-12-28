package dev.hivens.packs.launches

import dev.hivens.accounts.sessions.api.LaunchIdentity
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.ProviderView
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.accounts.sessions.api.SignInFailure
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.launch.LaunchError
import dev.hivens.launch.LaunchLogEvent
import dev.hivens.launch.LaunchState
import dev.hivens.launch.PrepareStage
import dev.hivens.notices.api.NoticeCall
import dev.hivens.notices.api.Severity
import dev.hivens.packs.PackActions
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.LaunchTarget
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.api.SignInNeed
import dev.hivens.packs.launchPack
import dev.hivens.packs.notices.PostedNotices
import dev.hivens.packs.notices.packStrings
import dev.hivens.profile.page.api.ProfilePage
import io.mockk.every
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

/** Where the launch of a pack stands and what is said of it, over the states a launch reports. */
@OptIn(ExperimentalCoroutinesApi::class)
class PackLaunchesTest {

    private fun pack(id: String) =
        PackInstance(id = id, packRef = PackReference(PackOrigin("Shelf"), id, "1"), displayName = "Pack $id", instanceDirName = id, createdAtEpoch = 0)

    private val states = MutableStateFlow<LaunchState>(LaunchState.Idle)
    private val events = MutableSharedFlow<LaunchLogEvent>()
    private val board = PostedNotices()
    private val s = packStrings("en")
    private val notices = LaunchNotices(iconOf = { null }, strings = { s }, loaderName = { if (it == "unheard") "UnHeard Of" else it }).also { it.postOn(board) }

    private fun TestScope.launches() = PackLaunches(states, events, notices, backgroundScope)

    private fun test(body: suspend TestScope.() -> Unit) = runTest(UnconfinedTestDispatcher()) { body() }

    @Test
    fun `a launch is followed to its end, and what ran and ended is said`() = test {
        val launches = launches()
        states.value = LaunchState.Prepare(PrepareStage.INIT, 0f)
        launches.follow(pack("a"))
        assertEquals(mapOf<String, PackLaunch>("a" to PackLaunch.Preparing), launches.all.value)

        states.value = LaunchState.GameRunning(mockk(relaxed = true))
        assertEquals(PackLaunch.Running, launches.all.value["a"])
        states.value = LaunchState.Idle
        assertEquals(emptyMap(), launches.all.value)
        assertEquals(listOf(s.text("notifPackRunning", "Pack a"), s.text("notifPackSessionEnded", "Pack a")), board.posted.map { it.title })

        states.value = LaunchState.Prepare(PrepareStage.INIT, 0f)
        assertEquals(emptyMap(), launches.all.value, "the next launch is nobody's until it is followed")
    }

    @Test
    fun `a launch cancelled before the game came up says nothing of a session`() = test {
        val launches = launches()
        states.value = LaunchState.Prepare(PrepareStage.INIT, 0f)
        launches.follow(pack("a"))
        states.value = LaunchState.Idle
        assertEquals(emptyMap(), launches.all.value)
        assertEquals(emptyList(), board.posted.map { it.title })
    }

    private val signIn = NoticeCall(AccountKeys.SHOW_ACCOUNTS_ID, otherwise = NoticeCall(ProfilePage.OPEN_ID))

    private fun signInWith(provider: String) = NoticeCall(AccountKeys.SHOW_SIGN_IN_ID, provider, otherwise = signIn)

    @Test
    fun `Play with nobody signed in leads to the sign-in`() = test {
        val packs = mockk<PackRepository>().also { every { it.observe() } returns MutableStateFlow(listOf(pack("a"))) }
        val actions = mockk<PackActions>()
        launchPack("a", LaunchIdentity.Nobody, packs, actions, notices)
        assertEquals(listOf(signIn), board.posted.single().actions.map { it.call })
        assertEquals(s.text("notifReasonNobody"), board.posted.single().body)
    }

    @Test
    fun `Play with nobody signed in names who the pack is played with and leads to that sign-in`() = test {
        val providers = listOf(ProviderView("server", "The Server", ProviderView.PASSWORD), ProviderView("licence", "The Licence", ProviderView.DEVICE_CODE, licensed = true))
        val build = CachedManifestSnapshot("26.3", "fabric", "0.20.1", 25)
        val bound = pack("bound").copy(cachedManifest = build.copy(authRequirement = SignInNeed("server")))
        val free = pack("free").copy(cachedManifest = build)
        val packs = mockk<PackRepository>().also { every { it.observe() } returns MutableStateFlow(listOf(bound, free)) }
        for (id in listOf("bound", "free")) launchPack(id, LaunchIdentity.Nobody, packs, mockk<PackActions>(), notices, { providers })
        assertEquals(listOf(signInWith("server"), signInWith("licence")), board.posted.flatMap { p -> p.actions.map { it.call } })
        assertEquals(
            listOf(s.text("notifReasonMissingAuthProvider", "The Server", false), s.text("notifReasonMissingAuthProvider", "The Licence", true)),
            board.posted.map { it.body },
        )
    }

    @Test
    fun `a place asked for goes with the launch, and with nobody signed in nothing starts there either`() = test {
        val pack = pack("a")
        val packs = mockk<PackRepository>().also { every { it.observe() } returns MutableStateFlow(listOf(pack)) }
        val launched = mutableListOf<LaunchTarget?>()
        val actions = mockk<PackActions>().also { every { it.launch(pack, false, captureNullable(launched)) } returns true }
        val server = LaunchTarget.Server("play.example.org")

        launchPack("a", LaunchIdentity.Nobody, packs, actions, notices, target = server)
        assertEquals(listOf(signIn), board.posted.single().actions.map { it.call })
        for (target in listOf(server, null)) launchPack("a", LaunchIdentity.SignedIn(SessionData(playerName = "Alex")), packs, actions, notices, target = target)
        assertEquals(listOf<LaunchTarget?>(server, null), launched)
    }

    @Test
    fun `a pack followed next lets go of the one before, whose end was never seen`() = test {
        val launches = launches()
        states.value = LaunchState.Prepare(PrepareStage.INIT, 0f)
        launches.follow(pack("a"))
        launches.follow(pack("b"))
        states.value = LaunchState.GameRunning(mockk(relaxed = true))
        assertEquals(mapOf<String, PackLaunch>("b" to PackLaunch.Running), launches.all.value)
        assertEquals(listOf("pack:b:launch"), board.posted.map { it.sourceKey })
    }

    @Test
    fun `a game with no natives here names the loaders that help by their own names, in every shipped language`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val said = packStrings(language)
            val posted = PostedNotices()
            val notices = LaunchNotices({ null }, { said }, { if (it == "unheard") "UnHeard Of" else it }).also { it.postOn(posted) }
            notices.failed(pack("a"), LaunchError.NoNatives(listOf("unheard", "other")))
            notices.failed(pack("a"), LaunchError.NoNatives())

            val (named, none) = posted.posted.map { it.body.orEmpty() }
            assertTrue("UnHeard Of, other" in named, "$language: $named")
            assertEquals(said.text("notifReasonNoNativesNoLoader"), none, language)
            assertFalse("{0}" in named || "{0}" in none || none == "notifReasonNoNativesNoLoader", "$language: $named / $none")
        }
    }

    @Test
    fun `a failure stays with its pack and leads to the console, one of a sign-in to the accounts, and offline only where there was one`() = test {
        val launches = launches()
        states.value = LaunchState.Error(LaunchError.ExitCode(1))
        launches.follow(pack("a"))
        assertEquals(PackLaunch.Failed, launches.all.value["a"])
        assertEquals(listOf(NoticeCall(ConsoleKeys.SHOW_ID)), board.posted.single().actions.map { it.call })

        states.value = LaunchState.Error(LaunchError.MissingAuthProvider("microsoft"))
        launches.follow(pack("a"))
        assertEquals(listOf(signInWith("microsoft"), NoticeCall(ConsoleKeys.SHOW_ID)), board.posted.last().actions.map { it.call })

        states.value = LaunchState.Error(LaunchError.MissingAuthProvider("microsoft", signedInBefore = true))
        launches.follow(pack("a"))
        assertEquals(
            listOf(signInWith("microsoft"), NoticeCall(ConsoleKeys.SHOW_ID), NoticeCall(PackKeys.PLAY_OFFLINE_ID, "a")),
            board.posted.last().actions.map { it.call },
        )
        assertEquals(Severity.Critical, board.posted.last().severity)
    }

    @Test
    fun `a sign-in this build does not have is named, and offers neither a sign-in nor offline`() {
        for (language in listOf("en", "ru", "de", "ja")) {
            val said = packStrings(language)
            val posted = PostedNotices()
            val notices = LaunchNotices({ null }, { said }, { it }).also { it.postOn(posted) }
            notices.failed(pack("a"), LaunchError.NoSuchProvider("elyby"))
            notices.failed(pack("a"), LaunchError.NoSuchProvider(null))

            val (named, licence) = posted.posted.map { it.body.orEmpty() }
            assertTrue("elyby" in named, "$language: $named")
            assertEquals(said.text("notifReasonNoLicenceProvider"), licence, language)
            assertFalse(licence == "notifReasonNoLicenceProvider", language)
            assertEquals(listOf(NoticeCall(ConsoleKeys.SHOW_ID)), posted.posted.flatMap { p -> p.actions.map { it.call } }.distinct(), language)
        }
    }

    @Test
    fun `what a version lacks to open its window is the reason of the refusal`() = test {
        val launches = launches()
        states.value = LaunchState.Prepare(PrepareStage.INIT, 0f)
        launches.follow(pack("a"))
        states.value = LaunchState.Error(LaunchError.NoWindow)
        assertEquals("pack:a:launch" to s.text("notifReasonNoWindow"), board.posted.last().let { it.sourceKey to it.body })
    }

    @Test
    fun `a session that was not refreshed is said apart from the launch, each cause with its own advice`() = test {
        val launches = launches()
        states.value = LaunchState.Prepare(PrepareStage.INIT, 0f)
        launches.follow(pack("a"))
        events.emit(LaunchLogEvent.Launching)
        assertEquals(emptyList(), board.posted.map { it.title }, "nothing is said of what says nothing about the session")

        SignInFailure.entries.forEach { events.emit(LaunchLogEvent.AuthFailed("boom", it)) }
        assertEquals(setOf("auth:a"), board.posted.map { it.sourceKey }.toSet())
        assertEquals(SignInFailure.entries.size, board.posted.map { it.body }.toSet().size)
        assertEquals(Severity.Critical, board.posted[SignInFailure.entries.indexOf(SignInFailure.Rejected)].severity, "the join will be refused too")

        states.value = LaunchState.Idle
        events.emit(LaunchLogEvent.AuthFailed("late", SignInFailure.Unknown))
        assertNull(board.posted.drop(SignInFailure.entries.size).firstOrNull { it.sourceKey == "auth:a" }, "a launch that ended is no longer listened for")
    }

    @Test
    fun `what one launch went ahead without is taken back by the next, and what was removed stays told`() = test {
        val launches = launches()
        states.value = LaunchState.Prepare(PrepareStage.INIT, 0f)
        launches.follow(pack("a"))
        events.emit(LaunchLogEvent.InstanceUnverified)
        events.emit(LaunchLogEvent.AuthFailed("boom", SignInFailure.Unreachable))
        assertEquals(emptyList(), board.dismissed)

        launches.follow(pack("b"))
        assertEquals(emptyList(), board.dismissed, "another pack's launch says nothing of this one")
        launches.follow(pack("a"))
        assertEquals(listOf("content:a", "auth:a"), board.dismissed)

        events.emit(LaunchLogEvent.ForeignContentRemoved(listOf("mods/added.jar")))
        launches.follow(pack("a"))
        assertEquals(listOf("content:a", "auth:a"), board.dismissed)
    }

    @Test
    fun `a pack that is not installed is said at each press and taken back once it launches`() = test {
        val installed = MutableStateFlow(emptyList<PackInstance>())
        val packs = mockk<PackRepository>().also { every { it.observe() } returns installed }
        val actions = mockk<PackActions>().also { every { it.launch(any(), any(), any()) } returns true }
        val identity = LaunchIdentity.SignedIn(SessionData(playerName = "Alex"))
        fun press() = launchPack("a", identity, packs, actions, notices)

        press()
        press()
        assertEquals(listOf("pack:a:missing", "pack:a:missing"), board.posted.map { it.sourceKey })

        installed.value = listOf(pack("a"))
        press()
        assertEquals(listOf("pack:a:missing"), board.dismissed)
    }
}
