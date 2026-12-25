package dev.hivens.packs.launches

import dev.hivens.accounts.LaunchIdentity
import dev.hivens.accounts.TwoFactorLaunchGate
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.auth.SessionData
import dev.hivens.console.api.ConsoleKeys
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.core.data.SettingsData
import dev.hivens.launch.AuthRefreshFailure
import dev.hivens.launch.LaunchError
import dev.hivens.launch.LaunchLogEvent
import dev.hivens.launch.LaunchState
import dev.hivens.launch.PrepareStage
import dev.hivens.notices.api.NoticeCall
import dev.hivens.notices.api.Severity
import dev.hivens.packs.PackActions
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackKeys
import dev.hivens.packs.api.PackLaunch
import dev.hivens.packs.api.PackOrigin
import dev.hivens.packs.api.PackReference
import dev.hivens.packs.api.PackRepository
import dev.hivens.packs.launchPack
import dev.hivens.packs.notices.PostedNotices
import dev.hivens.packs.notices.packStrings
import io.mockk.every
import io.mockk.mockk
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Where the launch of a pack stands and what is said of it, over the states a launch reports. */
@OptIn(ExperimentalCoroutinesApi::class)
class PackLaunchesTest {

    private fun pack(id: String) =
        PackInstance(id = id, packRef = PackReference(PackOrigin("Shelf"), id, "1"), displayName = "Pack $id", instanceDirName = id, createdAtEpoch = 0)

    private val states = MutableStateFlow<LaunchState>(LaunchState.Idle)
    private val events = MutableSharedFlow<LaunchLogEvent>()
    private val board = PostedNotices()
    private val gate = TwoFactorLaunchGate()
    private val relaunched = ArrayList<Pair<SessionData, String>>()
    private var offline = false
    private val s = packStrings("en")
    private val notices = LaunchNotices(iconOf = { null }, canPlayOffline = { offline }, strings = { s }).also { it.postOn(board) }

    private fun TestScope.launches(secondFactor: TwoFactorLaunchGate? = gate) = PackLaunches(states, events, notices, secondFactor, backgroundScope) { session, pack ->
        relaunched += session to pack.id
        states.value = LaunchState.Prepare(PrepareStage.INIT, 0f)
        true
    }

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

    @Test
    fun `Play with nobody signed in and no name leads to the sign-in`() = test {
        val packs = mockk<PackRepository>().also { every { it.observe() } returns MutableStateFlow(listOf(pack("a"))) }
        val actions = mockk<PackActions>()
        val settings = mockk<ISettingsService>().also { every { it.getSettings() } returns SettingsData() }
        launchPack("a", LaunchIdentity.Nobody, packs, actions, settings, null, notices, this)
        withContext(Dispatchers.IO) { withTimeout(5.seconds) { while (board.posted.isEmpty()) delay(10) } }
        assertEquals(listOf(NoticeCall(AccountKeys.SHOW_ACCOUNTS_ID)), board.posted.single().actions.map { it.call })
        assertEquals(s.text("notifReasonNobody"), board.posted.single().body)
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
    fun `a failure stays with its pack and leads to the console, and offline where the sign-in failed and there is a name`() = test {
        val launches = launches()
        states.value = LaunchState.Error(LaunchError.ExitCode(1))
        launches.follow(pack("a"))
        assertEquals(PackLaunch.Failed, launches.all.value["a"])
        assertEquals(listOf(NoticeCall(ConsoleKeys.SHOW_ID)), board.posted.single().actions.map { it.call })

        offline = true
        states.value = LaunchState.Error(LaunchError.MissingAuthProvider("microsoft"))
        launches.follow(pack("a"))
        assertEquals(listOf(NoticeCall(ConsoleKeys.SHOW_ID), NoticeCall(PackKeys.PLAY_OFFLINE_ID, "a")), board.posted.last().actions.map { it.call })
        assertEquals(Severity.Critical, board.posted.last().severity)
    }

    @Test
    fun `a launch that waits on a code is no failure, and starts the same pack again with its session`() = test {
        val launches = launches()
        states.value = LaunchState.Error(LaunchError.TwoFactorExpired)
        launches.follow(pack("a"))
        assertEquals(emptyMap(), launches.all.value)
        assertEquals(emptyList(), board.posted.map { it.title })
        assertEquals("Pack a", assertNotNull(gate.pending.value).label)

        val fresh = SessionData(playerName = "Steve")
        gate.resume(fresh)
        assertEquals(listOf(fresh to "a"), relaunched)
        assertEquals(PackLaunch.Preparing, launches.all.value["a"])
    }

    @Test
    fun `with nobody to ask for a code the launch failed`() = test {
        val launches = launches(secondFactor = null)
        states.value = LaunchState.Error(LaunchError.TwoFactorExpired)
        launches.follow(pack("a"))
        assertEquals(PackLaunch.Failed, launches.all.value["a"])
        assertEquals(s.text("notifReasonTwoFactorExpired"), board.posted.single().body)
    }

    @Test
    fun `a session that was not refreshed is said apart from the launch, each cause with its own advice`() = test {
        val launches = launches()
        states.value = LaunchState.Prepare(PrepareStage.INIT, 0f)
        launches.follow(pack("a"))
        events.emit(LaunchLogEvent.Launching)
        assertEquals(emptyList(), board.posted.map { it.title }, "nothing is said of what says nothing about the session")

        AuthRefreshFailure.entries.forEach { events.emit(LaunchLogEvent.AuthFailed("boom", it)) }
        assertEquals(setOf("auth:a"), board.posted.map { it.sourceKey }.toSet())
        assertEquals(AuthRefreshFailure.entries.size, board.posted.map { it.body }.toSet().size)
        assertEquals(Severity.Critical, board.posted[AuthRefreshFailure.entries.indexOf(AuthRefreshFailure.Rejected)].severity, "the join will be refused too")

        states.value = LaunchState.Idle
        events.emit(LaunchLogEvent.AuthFailed("late", AuthRefreshFailure.Unknown))
        assertNull(board.posted.drop(AuthRefreshFailure.entries.size).firstOrNull { it.sourceKey == "auth:a" }, "a launch that ended is no longer listened for")
    }

    @Test
    fun `a pack that is not installed is said at each press and taken back once it launches`() = test {
        val installed = MutableStateFlow(emptyList<PackInstance>())
        val packs = mockk<PackRepository>().also { every { it.observe() } returns installed }
        val actions = mockk<PackActions>().also { every { it.launch(any(), any()) } returns true }
        val identity = LaunchIdentity.SignedIn(SessionData(playerName = "Alex"))
        fun press() = launchPack("a", identity, packs, actions, mockk<ISettingsService>(), null, notices, backgroundScope)

        press()
        press()
        assertEquals(listOf("pack:a:missing", "pack:a:missing"), board.posted.map { it.sourceKey })

        installed.value = listOf(pack("a"))
        press()
        assertEquals(listOf("pack:a:missing"), board.dismissed)
    }
}
