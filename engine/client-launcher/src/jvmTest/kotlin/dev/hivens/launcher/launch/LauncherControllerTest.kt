package dev.hivens.launcher.launch

import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.BuildEntry
import dev.hivens.packs.api.ContentToggle
import dev.hivens.packs.api.BuildReader
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.PackRepair
import dev.hivens.packs.api.PackRepairer
import dev.hivens.packs.api.PackWorks
import dev.hivens.packs.api.SourcePackWork
import dev.hivens.launch.api.LaunchDefaults
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.packs.api.LaunchTarget
import dev.hivens.launch.GameProcess
import dev.hivens.launch.ILauncherService
import dev.hivens.launch.IJavaManager
import dev.hivens.launch.LaunchError
import dev.hivens.launch.LaunchHandle
import dev.hivens.launch.LaunchLogEvent
import dev.hivens.launch.LaunchState
import dev.hivens.launch.LauncherController
import dev.hivens.launch.SpawnResult
import dev.hivens.launch.InstanceWorkRegistry
import dev.hivens.packs.api.InstanceWork

import dev.hivens.accounts.sessions.api.GameSessions
import dev.hivens.accounts.provider.api.GameTerms
import dev.hivens.accounts.sessions.api.SessionAnswer
import dev.hivens.accounts.sessions.api.SignInFailure
import dev.hivens.packs.api.PackRepository
import dev.hivens.pack.content.ModRoster
import dev.hivens.pack.content.RosterVerdict
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.packs.api.SignInNeed
import dev.hivens.packs.api.PackInstance
import dev.hivens.packs.api.PackOrigin
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.core.data.SettingsData
import dev.hivens.launcher.sources.EngineSources
import dev.hivens.manifest.FileData
import dev.hivens.manifest.FileManifest
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.slot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.awaitCancellation
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteRecursively
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Smoke + edge tests for the post-B1 [LauncherController]. Mocking strategy:
 *
 * - **Interfaces** (`ISettingsService`, `ILauncherService`, …) are mocked
 *   with `mockk()` since they go through `java.lang.reflect.Proxy` and do
 *   not require Byte Buddy class retransformation.
 * - **The accounts** are [accounts], a function that answers what a launch asks of them.
 *
 * `appScope` is the `TestScope` from [runTest] so the launch coroutine
 * runs on the virtual-time dispatcher and `advanceUntilIdle()` deterministically
 * drains it. The mocked `LaunchHandle.awaitExit()` returns synchronously, so
 * the state machine sweeps through `GameRunning` and lands in `Idle` within
 * a single dispatcher tick -- tests assert the **terminal** state plus
 * the events emitted along the way.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LauncherControllerTest {

    private lateinit var sandbox: Path

    /** What the accounts answer a launch, by the provider or null for a licence: a session made anew. */
    private var accounts: suspend (provider: String?) -> SessionAnswer = {
        SessionAnswer.Ready(SessionData(playerName = "tester", uuid = "u", accessToken = "fresh-token"))
    }

    /** The accounts somebody signed in to before, by the same. */
    private var kept: (provider: String?) -> SessionAnswer = { SessionAnswer.Ready(SessionData(playerName = "tester", uuid = "u", accessToken = "kept-token")) }

    /** The providers a session was asked of, null for a licence. */
    private val asked = mutableListOf<String?>()

    private val sessions = object : GameSessions {
        override suspend fun open(provider: String?, label: String): SessionAnswer {
            asked += provider
            return accounts(provider)
        }

        override suspend fun known(provider: String?): SessionAnswer = kept(provider)
    }
    private val repairer = mockk<PackRepairer>()
    private val contents = mockk<BuildReader>()

    /** The source of every pack here. */
    private val source = object : SourcePackWork {
        override val repairer: PackRepairer = this@LauncherControllerTest.repairer
        override val contents: BuildReader = this@LauncherControllerTest.contents
    }
    private lateinit var roster: ModRoster

    /** What the launch did to the instance before the spawn, in order. */
    private val steps = mutableListOf<String>()
    private lateinit var settingsService: ISettingsService
    private lateinit var javaManagerService: IJavaManager
    private lateinit var launcherService: ILauncherService
    private lateinit var packRepository: PackRepository
    private val work = InstanceWorkRegistry()

    @BeforeTest
    fun setUp() {
        sandbox = Files.createTempDirectory("aura-launcher-controller-test-")

        settingsService    = mockk()
        javaManagerService = mockk()
        launcherService    = mockk()

        packRepository     = mockk(relaxed = true)
        // The interface's own read-then-write, so a test that stubs get and captures
        // put sees an update the way the production default performs it.
        coEvery { packRepository.update(any(), any()) } coAnswers {
            val transform = secondArg<(PackInstance) -> PackInstance>()
            packRepository.get(firstArg())?.let { current -> transform(current).also { packRepository.put(it) } }
        }

        // An installed pack carries a roster, so the default fixture is a verified
        // instance; the unverified case is its own test.
        roster = mockk()
        coEvery { roster.enforce(any(), any(), any()) } answers { steps += "roster"; RosterVerdict(verified = true) }
    }

    @OptIn(kotlin.io.path.ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() {
        val _ = runCatching { sandbox.deleteRecursively() }
    }

    /** A game that answers what a test asks of it, and that a launcher started later does not find. */
    private fun gameHandle(): LaunchHandle = mockk<LaunchHandle>(relaxed = true).also { every { it.process } returns null }

    private fun newController(
        scope: TestScope,
        defaults: () -> LaunchDefaults = ::LaunchDefaults,
        // No ticks unless a test asks for them: one every half minute of virtual time keeps a running game's launch
        // from ever being idle.
        playTick: Duration = Duration.INFINITE,
        nanoTime: () -> Long = System::nanoTime,
        works: PackWorks = PackWorks { source },
        findGame: (GameProcess) -> LaunchHandle? = { null },
    ) = LauncherController(
        sessions           = { sessions },
        settingsService    = settingsService,
        launcherService    = launcherService,
        packRepository     = packRepository,
        works              = works,
        roster             = roster,
        carriedBy          = { _, _ -> null },
        settlePending      = { steps += "settle"; emptyList() },
        dataDirectory      = sandbox,
        appScope           = scope,
        work               = work,
        launchDefaults     = defaults,
        playTick           = playTick,
        nanoTime           = nanoTime,
        findGame           = findGame,
    )

    @Test
    fun `pack-centric launch with cached manifest spawns and bumps lastPlayed`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()

        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        coEvery {
            launcherService.launchPackClient(
                sessionData        = any(),
                manifest           = any(),
                runtime            = any(),
                clientRootPath     = any(),
                adaptiveEnabled    = any(),
                terms              = any(),
                boundLaunch        = any(), seal        = any(), displayName        = any(),
                onLog              = any(),
            )
        } returns SpawnResult.Started(handle)

        // PackInstance with cachedManifest already filled AND no auth
        // requirement -- the pass-through case. SC-bound packs are
        // covered separately further down; this test asserts the
        // launch flow for vanilla / future offline-only packs lands
        // in Idle with nobody asked to sign in.
        val instance = dev.hivens.packs.api.PackInstance(
            id                    = "i-1",
            packRef               = dev.hivens.packs.api.PackReference(
                origin  = EngineSources.Mirror,
                id      = "modern-explorer",
                version = "2026.05.26.1",
            ),
            displayName           = "Modern Explorer",
            instanceDirName       = "modern-explorer-i-1",
            createdAtEpoch        = 0L,
            lastPlayedEpochOrZero = 0L,
            pinnedPackVersion     = "2026.05.26.1",
            cachedManifest        = dev.hivens.packs.api.CachedManifestSnapshot(
                minecraftVersion = "1.12.2",
                loaderName       = "forge",
                loaderVersion    = "14.23.5.2922",
                javaMajor        = 8,
            ),
        )
        // The clientDir is materialised by the install flow; the
        // controller refuses to launch when it is missing, so the test
        // pre-creates it.
        Files.createDirectories(sandbox.resolve("instances").resolve(instance.instanceDirName))

        // Two writes land: onSpawned bumps lastPlayed, then onExit re-reads the
        // persisted instance (via get) and adds the session's playtime. get()
        // returns the latest put, so the exit write builds on the lastPlayed bump
        // instead of clobbering it. No cached-manifest write happens because the
        // instance arrived pre-populated.
        val puts = mutableListOf<dev.hivens.packs.api.PackInstance>()
        coJustRun { packRepository.put(capture(puts)) }
        coEvery { packRepository.get(any()) } answers { puts.lastOrNull() ?: instance }

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = instance,
        )
        advanceUntilIdle()

        assertEquals(LaunchState.Idle, controller.state.value)
        coVerify(exactly = 2) { packRepository.put(any()) }
        assertTrue(puts.first().lastPlayedEpochOrZero > 0, "spawn bumps lastPlayed")
        assertTrue(puts.last().lastPlayedEpochOrZero > 0, "exit preserves lastPlayed (re-read, not clobbered)")
    }

    /**
     * The settings surfaces warn before rewriting the files of a pack that is
     * playing, so they need to know which pack that is. [LaunchState] does not say
     * -- it is the frontend-agnostic contract and carries no target identity.
     */
    @Test
    fun `the running pack is named while it plays and forgotten once it exits`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()

        lateinit var controller: LauncherController
        var namedDuringSession: String? = null
        val handle = gameHandle()
        // The one moment the process is live: the flow is parked in the wait.
        coEvery { handle.awaitExit() } answers {
            namedDuringSession = controller.runningPackInstanceId.value
            0
        }
        coEvery {
            launcherService.launchPackClient(
                sessionData        = any(),
                manifest           = any(),
                runtime            = any(),
                clientRootPath     = any(),
                adaptiveEnabled    = any(),
                terms              = any(),
                boundLaunch        = any(), seal        = any(), displayName        = any(),
                onLog              = any(),
            )
        } returns SpawnResult.Started(handle)

        val instance = dev.hivens.packs.api.PackInstance(
            id                    = "i-running",
            packRef               = dev.hivens.packs.api.PackReference(
                origin  = EngineSources.Mirror,
                id      = "modern-explorer",
                version = "2026.05.26.1",
            ),
            displayName           = "Modern Explorer",
            instanceDirName       = "modern-explorer-i-running",
            createdAtEpoch        = 0L,
            pinnedPackVersion     = "2026.05.26.1",
            cachedManifest        = dev.hivens.packs.api.CachedManifestSnapshot(
                minecraftVersion = "1.12.2",
                loaderName       = "forge",
                loaderVersion    = "14.23.5.2922",
                javaMajor        = 8,
            ),
        )
        Files.createDirectories(sandbox.resolve("instances").resolve(instance.instanceDirName))
        coEvery { packRepository.get(any()) } returns instance

        controller = newController(this)
        assertNull(controller.runningPackInstanceId.value, "nothing is playing before the launch")

        controller.launchPackInstance(
            packInstance = instance,
        )
        advanceUntilIdle()

        assertEquals("i-running", namedDuringSession)
        assertNull(controller.runningPackInstanceId.value, "and nothing is playing once the process is gone")
    }

    private fun packInstance(id: String) = dev.hivens.packs.api.PackInstance(
        id                    = id,
        packRef               = dev.hivens.packs.api.PackReference(
            origin  = EngineSources.Mirror,
            id      = "modern-explorer",
            version = "2026.05.26.1",
        ),
        displayName           = "Pack $id",
        instanceDirName       = "dir-$id",
        createdAtEpoch        = 0L,
        pinnedPackVersion     = "2026.05.26.1",
        cachedManifest        = dev.hivens.packs.api.CachedManifestSnapshot(
            minecraftVersion = "1.12.2",
            loaderName       = "forge",
            loaderVersion    = "14.23.5.2922",
            javaMajor        = 8,
        ),
    )

    /** Launches [pack] with the service reporting [resolved] as the loader version it used. */
    private suspend fun TestScope.launchResolving(pack: PackInstance, resolved: String): List<PackInstance> {
        every { settingsService.getSettings() } returns SettingsData()
        Files.createDirectories(sandbox.resolve("instances").resolve(pack.instanceDirName))
        val puts = mutableListOf<PackInstance>()
        coJustRun { packRepository.put(capture(puts)) }
        coEvery { packRepository.get(pack.id) } answers { puts.lastOrNull() ?: pack }
        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        coEvery {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SpawnResult.Started(handle, resolvedLoaderVersion = resolved)
        newController(this).launchPackInstance(pack)
        advanceUntilIdle()
        return puts
    }

    /**
     * A blank version was "the latest" asked again on every launch: it moved under the
     * pack, reran a Forge installer at each new promotion, and needed the network.
     */
    @Test
    fun `a pack that named no loader version is pinned to the one its launch resolved`() = runTest {
        val blank = packInstance("i-blank").let { it.copy(cachedManifest = it.cachedManifest!!.copy(loaderName = "fabric", loaderVersion = "")) }

        val puts = launchResolving(blank, resolved = "0.16.14")

        assertEquals("0.16.14", puts.last().cachedManifest?.loaderVersion)
    }

    /** A record from before the runtime was kept with it. */
    @Test
    fun `a pack with no runtime kept asks its source what the build it is on runs on, and keeps that`() = runTest {
        val kept = packInstance("i-old")
        val runs = checkNotNull(kept.cachedManifest)
        coEvery { contents.read(kept.packRef.id, kept.installedVersion) } returns BuildContents(emptyList(), runs)

        val puts = launchResolving(kept.copy(cachedManifest = null), resolved = runs.loaderVersion)

        assertEquals(runs, puts.first().cachedManifest)
        coVerify(exactly = 1) { contents.read(any(), any()) }
    }

    /** The record does not hold whose word its Java is, and Mojang's was taken over the author's. */
    @Test
    fun `a record from before the author's Java was marked is launched with it where the source always names one`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        val pack = packInstance("i-java").let { it.copy(cachedManifest = it.cachedManifest!!.copy(javaMajor = 17)) }
        Files.createDirectories(sandbox.resolve("instances").resolve(pack.instanceDirName))
        coEvery { packRepository.get(pack.id) } returns pack
        val launched = slot<CachedManifestSnapshot>()
        coEvery {
            launcherService.launchPackClient(any(), capture(launched), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SpawnResult.Failed(LaunchError.NoNatives())

        val naming = PackWorks { object : SourcePackWork { override val namesJava = true } }
        newController(this, works = naming).launchPackInstance(pack)
        advanceUntilIdle()

        assertEquals(17, launched.captured.declaredJava)
    }

    /** Legacy Forge substitutes a published build for one that never was; the pack keeps what it names. */
    @Test
    fun `a named loader version is left as the pack names it`() = runTest {
        val named = packInstance("i-named")

        val puts = launchResolving(named, resolved = "14.23.5.2864")

        assertTrue(puts.none { it.cachedManifest?.loaderVersion == "14.23.5.2864" }, "got ${puts.map { it.cachedManifest?.loaderVersion }}")
    }

    /**
     * A toggle owns one field and must write only that one.
     *
     * The record the Content tab holds was captured when it rendered. An apply
     * committing in between moves the pinned version and both manifests, and writing
     * the captured copy back whole put all three back to the build the update had
     * just left, so a checkbox silently undid an update.
     */
    @Test
    fun `an optional-content flip does not write back the build the update just left`() = runTest {
        val stale = packInstance("i-toggle")
        // What the registry holds by the time the flip lands: the apply has moved on.
        val applied = stale.copy(
            packRef = stale.packRef.copy(version = "2026.06.01.1"),
            pinnedPackVersion = "2026.06.01.1",
        )
        val puts = mutableListOf<dev.hivens.packs.api.PackInstance>()
        coEvery { packRepository.get("i-toggle") } returns applied
        coEvery { contents.read(any(), "2026.06.01.1") } returns BuildContents(emptyList())
        coJustRun { packRepository.put(capture(puts)) }

        val controller = newController(this)
        val returned = controller.setOptionalMods(
            instance = stale,
            contents = BuildContents(emptyList()),
            toggles = listOf(dev.hivens.packs.api.ContentToggle("modrinth:abc", enabled = false)),
        )
        advanceUntilIdle()

        val written = puts.single()
        assertEquals("2026.06.01.1", written.pinnedPackVersion, "the flip must not roll the pin back")
        assertEquals("2026.06.01.1", written.packRef.version, "nor the reference it was applied to")
        assertEquals(
            listOf(dev.hivens.packs.api.ContentToggle("modrinth:abc", enabled = false)),
            written.optionalContent,
            "and the field the toggle does own is the one that changed",
        )
        assertEquals("2026.06.01.1", returned.pinnedPackVersion, "the caller adopts the record as written")
    }

    /** The names the choice was made on are gone with the build, so nothing was renamed and the mod loaded though it was off. */
    @Test
    fun `a mod switched while its pack was updated is switched under the name the new build gives it`() = runTest {
        fun build(file: String) = BuildContents(listOf(BuildEntry("mods/$file", key = "modrinth:a", sha1 = file, size = 1, optional = true)))
        val seen = packInstance("i-moved")
        val updated = seen.copy(packRef = seen.packRef.copy(version = "2"), pinnedPackVersion = "2")
        val puts = mutableListOf<PackInstance>()
        coEvery { packRepository.get(seen.id) } answers { puts.lastOrNull() ?: updated }
        coJustRun { packRepository.put(capture(puts)) }
        coEvery { contents.read(any(), "2") } returns build("a-2.jar")
        val mods = Files.createDirectories(sandbox.resolve("instances").resolve(seen.instanceDirName).resolve("mods"))
        Files.writeString(mods.resolve("a-2.jar"), "a-2.jar")

        newController(this).setOptionalMods(seen, build("a-1.jar"), listOf(ContentToggle("modrinth:a", enabled = false)))

        assertTrue(Files.exists(mods.resolve("a-2.jar.disabled")))
        assertFalse(Files.exists(mods.resolve("a-2.jar")))
    }

    /** The switch stayed where the player put it and the record kept a choice no file had taken. */
    @Test
    fun `a choice the files do not take goes back on the record and is told to have failed`() = runTest {
        val pack = packInstance("i-refused").copy(optionalContent = listOf(ContentToggle("out", enabled = true)))
        val puts = mutableListOf<PackInstance>()
        coEvery { packRepository.get(pack.id) } answers { puts.lastOrNull() ?: pack }
        coJustRun { packRepository.put(capture(puts)) }
        val build = BuildContents(listOf(BuildEntry("mods/../../out.jar", key = "out", sha1 = "x", size = 1, optional = true)))

        val written = newController(this).setOptionalModsAsync(pack, build, listOf(ContentToggle("out", enabled = false)))

        assertEquals(false, written.await())
        assertEquals(pack.optionalContent, puts.last().optionalContent)
    }

    /**
     * The spawn wrote back the record captured before the click. Preparing a launch
     * takes a sign-in and possibly a catch-up repair, and an update committed in that
     * time was quietly reverted: pin, baseline and cached manifest back to the build
     * the update had just left.
     */
    @Test
    fun `the spawn does not write back the build an update just left`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        val clicked = packInstance("i-moved")
        Files.createDirectories(sandbox.resolve("instances").resolve(clicked.instanceDirName))
        val committed = clicked.copy(pinnedPackVersion = "2026.06.01.1")
        coEvery { packRepository.get("i-moved") } returns committed
        val puts = mutableListOf<PackInstance>()
        coJustRun { packRepository.put(capture(puts)) }
        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        coEvery {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SpawnResult.Started(handle)

        newController(this).launchPackInstance(clicked)
        advanceUntilIdle()

        val stamped = puts.first()
        assertEquals("2026.06.01.1", stamped.pinnedPackVersion, "the committed build stays")
        assertTrue(stamped.lastPlayedEpochOrZero > 0, "and the one field the spawn owns is written")
    }

    /**
     * A game told to stop has up to the termination grace left, and until it goes it
     * is still writing its instance. Stop used to reopen Play at once, so a second
     * launch could start beside it, and it cancelled the launch, which skipped the
     * tail that records the session: a stopped game left no playtime at all.
     */
    @Test
    fun `a stopped game holds the launcher until it exits, and its session is recorded`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()

        val first = packInstance("first")
        val second = packInstance("second")
        for (i in listOf(first, second)) {
            Files.createDirectories(sandbox.resolve("instances").resolve(i.instanceDirName))
        }
        coEvery { packRepository.get(any()) } answers { if (firstArg<String>() == "first") first else second }
        val puts = mutableListOf<PackInstance>()
        coJustRun { packRepository.put(capture(puts)) }

        // Uninterruptible, the way `Process.waitFor` is.
        val firstExit = CompletableDeferred<Int>()
        val firstHandle = gameHandle()
        coEvery { firstHandle.awaitExit() } coAnswers { withContext(NonCancellable) { firstExit.await() } }
        val secondHandle = gameHandle()
        coEvery { secondHandle.awaitExit() } returns 0

        val handles = ArrayDeque(listOf(firstHandle, secondHandle))
        coEvery {
            launcherService.launchPackClient(
                sessionData = any(), manifest = any(), runtime = any(), clientRootPath = any(),
                adaptiveEnabled = any(),
                terms = any(), boundLaunch = any(), seal = any(), displayName = any(),
                onLog = any(),
            )
        } answers { SpawnResult.Started(handles.removeFirst()) }

        val controller = newController(this)

        controller.launchPackInstance(first)
        advanceUntilIdle()
        assertEquals("first", controller.runningPackInstanceId.value)

        controller.abort()
        advanceUntilIdle()
        assertIs<LaunchState.Stopping>(controller.state.value, "stopping, not idle, while the process is alive")
        coVerify(exactly = 1) { firstHandle.terminate() }
        assertEquals(false, controller.launchPackInstance(second), "nothing starts beside a game still going")
        assertEquals("first", controller.runningPackInstanceId.value, "its files are still in use")

        firstExit.complete(143)
        advanceUntilIdle()
        assertEquals(LaunchState.Idle, controller.state.value, "a stop is not a crash")
        assertNull(controller.runningPackInstanceId.value)
        assertTrue(puts.any { it.id == "first" && it.lastPlayedEpochOrZero == 0L }, "the exit wrote the session's playtime")

        assertTrue(controller.launchPackInstance(second), "and the launcher is free again")
        advanceUntilIdle()
    }

    /** A pack's own Stop names that pack; a control left over from an ended launch must not end another game. */
    @Test
    fun `stopping one pack does nothing to another pack's game`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        val playing = packInstance("playing")
        Files.createDirectories(sandbox.resolve("instances").resolve(playing.instanceDirName))
        coEvery { packRepository.get(any()) } returns playing
        coJustRun { packRepository.put(any()) }
        val exit = CompletableDeferred<Int>()
        val handle = gameHandle()
        coEvery { handle.awaitExit() } coAnswers { withContext(NonCancellable) { exit.await() } }
        coEvery {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SpawnResult.Started(handle)

        val controller = newController(this)
        controller.launchPackInstance(playing)
        advanceUntilIdle()

        controller.abort("some-other-pack")
        advanceUntilIdle()

        assertIs<LaunchState.GameRunning>(controller.state.value)
        coVerify(exactly = 0) { handle.terminate() }
        exit.complete(0)
        advanceUntilIdle()
    }

    /**
     * Quitting the launcher and leaving the game running never reaches the launch's
     * own tail, which was the only writer of playtime, so the session went unrecorded.
     */
    /**
     * A running game's time is written every tick, so a launcher killed while it runs loses one tick and not the
     * session, and a night the machine slept through is not counted as played.
     */
    @Test
    fun `a running game's time is written as it goes, and a night of sleep is not`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        val playing = packInstance("ticking")
        Files.createDirectories(sandbox.resolve("instances").resolve(playing.instanceDirName))
        val puts = mutableListOf<PackInstance>()
        coJustRun { packRepository.put(capture(puts)) }
        coEvery { packRepository.get(any()) } answers { puts.lastOrNull() ?: playing }
        val exit = CompletableDeferred<Int>()
        val handle = gameHandle()
        coEvery { handle.awaitExit() } coAnswers { withContext(NonCancellable) { exit.await() } }
        coEvery {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SpawnResult.Started(handle)
        // The monotonic clock, moved by hand: virtual time for the ticks, this for what they read.
        var clock = 0L
        val second = 1_000_000_000L

        val controller = newController(this, playTick = 30.seconds, nanoTime = { clock })
        controller.launchPackInstance(playing)
        runCurrent()

        clock += 30 * second
        advanceTimeBy(30.seconds)
        runCurrent()
        assertEquals(30, puts.last().playtimeSeconds, "written while the game runs")

        clock += 8 * 3600 * second
        advanceTimeBy(30.seconds)
        runCurrent()
        assertEquals(30, puts.last().playtimeSeconds, "the night the machine slept is not played")

        clock += 30 * second
        advanceTimeBy(30.seconds)
        runCurrent()
        assertEquals(60, puts.last().playtimeSeconds, "and the play after it is")

        exit.complete(0)
        advanceUntilIdle()
    }

    @Test
    fun `a session left running on quit is recorded before the launcher goes`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        val playing = packInstance("left")
        Files.createDirectories(sandbox.resolve("instances").resolve(playing.instanceDirName))
        coEvery { packRepository.get(any()) } returns playing
        val puts = mutableListOf<PackInstance>()
        coJustRun { packRepository.put(capture(puts)) }
        val exit = CompletableDeferred<Int>()
        val handle = gameHandle()
        coEvery { handle.awaitExit() } coAnswers { withContext(NonCancellable) { exit.await() } }
        coEvery {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SpawnResult.Started(handle)

        val controller = newController(this)
        controller.launchPackInstance(playing)
        advanceUntilIdle()
        val beforeQuit = puts.size

        controller.settleSessionForQuit()

        assertEquals(beforeQuit + 1, puts.size, "the playtime so far is written before the process goes")
        coVerify(exactly = 0) { handle.terminate() }
        exit.complete(0)
        advanceUntilIdle()
    }

    /** The launcher started next knew nothing of it: its hours stopped, and an update could rewrite the pack under it. */
    @Test
    fun `a game left running is found by the next launcher and its hours go on`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        val playing = packInstance("left-and-found")
        Files.createDirectories(sandbox.resolve("instances").resolve(playing.instanceDirName))
        val puts = mutableListOf<PackInstance>()
        coJustRun { packRepository.put(capture(puts)) }
        coEvery { packRepository.get(any()) } answers { puts.lastOrNull() ?: playing }
        val process = GameProcess(pid = 7, startedAtMillis = 1_000)
        fun game(exit: CompletableDeferred<Int>) = mockk<LaunchHandle>(relaxed = true).also {
            every { it.process } returns process
            coEvery { it.awaitExit() } coAnswers { withContext(NonCancellable) { exit.await() } }
        }
        val seenByFirst = CompletableDeferred<Int>()
        coEvery {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SpawnResult.Started(game(seenByFirst))
        newController(this).launchPackInstance(playing)
        runCurrent()

        var clock = 0L
        val exit = CompletableDeferred<Int>()
        val found = game(exit)
        val next = newController(this, playTick = 30.seconds, nanoTime = { clock }, findGame = { found.takeIf { _ -> it == process } })
        assertEquals(playing.id, next.runningPackInstanceId.value, "known before anybody can ask")
        assertEquals(LaunchState.GameRunning(found), next.state.value)

        clock += 30 * 1_000_000_000L
        advanceTimeBy(30.seconds)
        runCurrent()
        assertEquals(30, puts.last().playtimeSeconds)

        exit.complete(0)
        advanceUntilIdle()
        assertEquals(LaunchState.Idle, next.state.value)
        assertNull(next.runningPackInstanceId.value)
        assertFalse(Files.exists(sandbox.resolve("running-game.json")), "a game that is over is not looked for")
        seenByFirst.complete(0)
        advanceUntilIdle()
    }

    @Test
    fun `a game that ended with no launcher up is let go of`() = runTest {
        Files.writeString(sandbox.resolve("running-game.json"), """{"packId":"gone","process":{"pid":7,"startedAtMillis":1000}}""")
        val controller = newController(this)
        assertEquals(LaunchState.Idle, controller.state.value)
        assertFalse(Files.exists(sandbox.resolve("running-game.json")))
    }

    /**
     * Build an SC-bound mirror pack with a cached manifest declaring
     * an explicit [SignInNeed]. The
     * matching instance dir is materialised in the sandbox so the
     * controller's "client dir missing" guard passes.
     */
    private fun scBoundPackInstance(
        id: String = "i-sc",
        displayName: String = "TestSC",
        packId: String = "test-sc",
        authRequirement: SignInNeed? = SignInNeed("smartycraft"),
        origin: PackOrigin = EngineSources.Mirror,
    ): dev.hivens.packs.api.PackInstance {
        val instance = dev.hivens.packs.api.PackInstance(
            id                    = id,
            packRef               = dev.hivens.packs.api.PackReference(
                origin  = origin,
                id      = packId,
                version = "v1",
            ),
            displayName           = displayName,
            instanceDirName       = "$packId-$id",
            createdAtEpoch        = 0L,
            lastPlayedEpochOrZero = 0L,
            pinnedPackVersion     = "v1",
            cachedManifest        = dev.hivens.packs.api.CachedManifestSnapshot(
                minecraftVersion = "1.12.2",
                loaderName       = "forge",
                loaderVersion    = "14.23.5.2922",
                javaMajor        = 8,
                authRequirement  = authRequirement,
            ),
        )
        Files.createDirectories(sandbox.resolve("instances").resolve(instance.instanceDirName))
        return instance
    }

    /**
     * The shape a launcher update leaves behind: a version that could not install
     * some of the pack's entries is replaced by one that can, and what it skipped is
     * still what sits in `mods/`. The roster check reads that as the instance not
     * being the pack, which is true, and used to answer by dropping the token and
     * saying nothing, over files the launcher could simply fetch.
     */
    @Test
    fun `an instance behind its pack is brought in line instead of launching without a token`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()

        // Behind the pack at the gate, in line once the missing files are fetched.
        coEvery { roster.enforce(any(), any(), any()) } returnsMany listOf(
            RosterVerdict(verified = false, mismatched = listOf("Botania.jar")),
            RosterVerdict(verified = true),
        )
        coEvery { repairer.repairForLaunch(any(), any()) } returns PackRepair(checked = 1, repaired = 1)

        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        val sessionPassed = slot<SessionData>()
        val boundPassed = slot<Boolean>()
        coEvery {
            launcherService.launchPackClient(
                sessionData        = capture(sessionPassed),
                manifest           = any(),
                runtime            = any(),
                clientRootPath     = any(),
                adaptiveEnabled    = any(),
                terms              = any(),
                boundLaunch        = capture(boundPassed), seal = any(), displayName = any(),
                onLog              = any(),
            )
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = scBoundPackInstance(),
        )
        advanceUntilIdle()

        coVerify(exactly = 1) { repairer.repairForLaunch(match { it.packRef.id == "test-sc" }, any()) }
        coVerify(exactly = 2) { roster.enforce(any(), any(), any()) }
        assertEquals(
            "fresh-token",
            sessionPassed.captured.accessToken,
            "once the instance matches the pack again the launch keeps its session",
        )
        assertTrue(boundPassed.captured, "and it is still the bound launch it always was")
    }

    /** A source that cannot be reached is not a reason to refuse a launch that was already going to be refused. */
    @Test
    fun `a repair that cannot reach the source leaves the launch unverified rather than failing it`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        coEvery { roster.enforce(any(), any(), any()) } returns
            RosterVerdict(verified = false, mismatched = listOf("Botania.jar"))
        coEvery { repairer.repairForLaunch(any(), any()) } throws IOException("offline")

        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        val sessionPassed = slot<SessionData>()
        coEvery {
            launcherService.launchPackClient(
                sessionData        = capture(sessionPassed),
                manifest           = any(),
                runtime            = any(),
                clientRootPath     = any(),
                adaptiveEnabled    = any(),
                terms              = any(),
                boundLaunch        = any(), seal = any(), displayName = any(),
                onLog              = any(),
            )
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = scBoundPackInstance(),
        )
        advanceUntilIdle()

        assertEquals(LaunchState.Idle, controller.state.value, "the launch still happens")
        assertEquals("", sessionPassed.captured.accessToken, "and it happens without a token, as before")
    }

    @Test
    fun `pack with SC requirement re-auths before spawn and uses the refreshed session`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()



        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        val sessionPassed = slot<SessionData>()
        coEvery {
            launcherService.launchPackClient(
                sessionData        = capture(sessionPassed),
                manifest           = any(),
                runtime            = any(),
                clientRootPath     = any(),
                adaptiveEnabled    = any(),
                terms              = any(),
                boundLaunch        = any(), seal        = any(), displayName        = any(),
                onLog              = any(),
            )
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }

        val instance = scBoundPackInstance()
        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = instance,
        )
        advanceUntilIdle()

        assertEquals(LaunchState.Idle, controller.state.value)
        assertEquals("fresh-token", sessionPassed.captured.accessToken, "spawn must use the refreshed session")
        assertEquals(listOf<String?>("smartycraft"), asked)
    }

    /** "Auto" shows the Microsoft account. A bound pack still signs in as the SmartyCraft one, name and password both. */
    @Test
    fun `a bound launch signs in as the SmartyCraft account when another one is shown`() = runTest {
        val session = capturePackSession(
            packInstance = scBoundPackInstance(),
        )

        assertEquals("fresh-token", session?.accessToken)
        assertEquals("tester", session?.playerName)
    }

    @Test
    fun `pack spawn failure surfaces the carried LaunchError, not Internal`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()

        // The service refused the spawn and returned SpawnResult.Failed carrying the semantic reason. Which
        // reason does not matter here: what is under test is that the controller surfaces what it was handed.
        coEvery {
            launcherService.launchPackClient(
                any(), any(), any(), any(), any(), any(), any(), any(), any(), any(),
            )
        } returns SpawnResult.Failed(LaunchError.NoNatives())

        val instance = scBoundPackInstance()
        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = instance,
        )
        advanceUntilIdle()

        val state = controller.state.value
        assertIs<LaunchState.Error>(state)
        assertEquals(
            LaunchError.NoNatives(), state.reason,
            "controller must surface the Failed result's error, not wrap it in Internal",
        )
    }

    @Test
    fun `a bound pack is refused by name where nobody is signed in with its provider`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()

        accounts = { SessionAnswer.NoAccount("smartycraft") }
        val instance = scBoundPackInstance()
        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = instance,
        )
        advanceUntilIdle()

        val state = controller.state.value
        assertIs<LaunchState.Error>(state)
        assertEquals(
            LaunchError.MissingAuthProvider("smartycraft"),
            state.reason,
        )
        coVerify(exactly = 0) {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `a pack with no values of its own is launched with the defaults as they stand then`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        var defaults = LaunchDefaults()
        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        val launched = slot<InstanceRuntime>()
        coEvery {
            launcherService.launchPackClient(
                sessionData = any(), manifest = any(), runtime = capture(launched), clientRootPath = any(),
                adaptiveEnabled = any(), terms = any(), boundLaunch = any(),
                seal = any(), displayName = any(), onLog = any(),
            )
        } returns SpawnResult.Started(handle)
        val bound = scBoundPackInstance()
        val instance = bound.copy(cachedManifest = bound.cachedManifest!!.copy(authRequirement = null))
        Files.createDirectories(sandbox.resolve("instances").resolve(instance.instanceDirName))
        coEvery { packRepository.get(any()) } returns instance

        val controller = newController(this, defaults = { defaults })
        defaults = LaunchDefaults(memoryMb = 6144, jvmArgs = "-XX:+UseZGC")
        controller.launchPackInstance(instance)
        advanceUntilIdle()

        assertEquals(6144, launched.captured.memoryMb)
        assertTrue(launched.captured.fixedMemory)
        assertEquals("-XX:+UseZGC", launched.captured.jvmArgs)
    }

    /** The choice is the launch's own now, and the field the launcher's settings still carry for an older build decides nothing. */
    @Test
    fun `whether memory adapts is asked of the defaults`() = runTest {
        every { settingsService.getSettings() } returns SettingsData(adaptiveMemoryEnabled = true)
        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        val adaptive = mutableListOf<Boolean>()
        coEvery {
            launcherService.launchPackClient(
                sessionData = any(), manifest = any(), runtime = any(), clientRootPath = any(),
                adaptiveEnabled = capture(adaptive), terms = any(), boundLaunch = any(),
                seal = any(), displayName = any(), onLog = any(),
            )
        } returns SpawnResult.Started(handle)
        val bound = scBoundPackInstance()
        val instance = bound.copy(cachedManifest = bound.cachedManifest!!.copy(authRequirement = null))
        Files.createDirectories(sandbox.resolve("instances").resolve(instance.instanceDirName))
        coEvery { packRepository.get(any()) } returns instance

        newController(this, defaults = { LaunchDefaults(adaptiveMemory = false) }).launchPackInstance(instance)
        advanceUntilIdle()

        assertEquals(listOf(false), adaptive)
    }

    /**
     * An SC-origin record used to derive a binding from its pack id. That binding
     * reached the auth step and the redirect, while every guard a bound launch runs
     * under read the manifest and stayed off: a live session for an unchecked game.
     */
    @Test
    fun `a smartycraft-origin record with no auth block launches unbound`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()

        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        val manifestPassed = slot<dev.hivens.packs.api.CachedManifestSnapshot>()
        val terms = slot<GameTerms>()
        val bound = slot<Boolean>()
        coEvery {
            launcherService.launchPackClient(
                sessionData = any(), manifest = capture(manifestPassed), runtime = any(),
                clientRootPath = any(),
                adaptiveEnabled = any(), terms = capture(terms), boundLaunch = capture(bound),
                seal = any(), displayName = any(), onLog = any(),
            )
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = scBoundPackInstance(
                packId          = "Industrial",
                displayName     = "Industrial",
                authRequirement = null,
                origin          = PackOrigin.Smartycraft,
            ),
        )
        advanceUntilIdle()

        assertEquals(listOf<String?>(null), asked, "a licence is asked for")
        assertNull(manifestPassed.captured.authRequirement, "no binding reaches the service")
        assertEquals(GameTerms(), terms.captured, "and the game is started with nothing of a provider")
        assertEquals(false, bound.captured)
    }

    /**
     * A pack from a source no module brings, a source the build has never heard of:
     * nothing the launch does asks its source, so it plays from what it has on disk.
     */
    @Test
    fun `a pack whose source is not loaded launches from what it has on disk`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        val spawned = slot<String>()
        coEvery {
            launcherService.launchPackClient(
                sessionData = any(), manifest = any(), runtime = any(),
                clientRootPath = any(),
                adaptiveEnabled = any(), terms = any(), boundLaunch = any(),
                seal = any(), displayName = capture(spawned), onLog = any(),
            )
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = scBoundPackInstance(displayName = "Cozy", authRequirement = null, origin = PackOrigin("Curseforge")),
        )
        advanceUntilIdle()

        assertEquals("Cozy", spawned.captured, "the game was started")
        assertEquals(LaunchState.Idle, controller.state.value, "and the launch ended clean")
    }

    @Test
    fun `a pack that names nobody is not started with another provider's terms`() = runTest {
        accounts = { provider -> SessionAnswer.Ready(SessionData(playerName = "tester", uuid = "u", accessToken = "t"), GameTerms(launcherName = provider)) }
        every { settingsService.getSettings() } returns SettingsData()

        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        val terms = slot<GameTerms>()
        coEvery {
            launcherService.launchPackClient(
                sessionData = any(), manifest = any(), runtime = any(), clientRootPath = any(),
                adaptiveEnabled = any(),
                terms = capture(terms),
                boundLaunch = any(), seal = any(), displayName = any(), onLog = any(),
            )
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = scBoundPackInstance(authRequirement = null, origin = EngineSources.Mirror),
        )
        advanceUntilIdle()

        assertEquals(GameTerms(), terms.captured, "the terms are of whoever gave the session")
    }

    @Test
    fun `a bound pack is started with the terms of the provider it names`() = runTest {
        val theirs = GameTerms(jvmArgs = listOf("-Dsessions.at=example.invalid"), launcherName = "theirs")
        accounts = { SessionAnswer.Ready(SessionData(playerName = "tester", uuid = "u", accessToken = "t"), theirs) }
        every { settingsService.getSettings() } returns SettingsData()

        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        val terms = slot<GameTerms>()
        coEvery {
            launcherService.launchPackClient(
                sessionData = any(), manifest = any(), runtime = any(), clientRootPath = any(),
                adaptiveEnabled = any(),
                terms = capture(terms),
                boundLaunch = any(), seal = any(), displayName = any(), onLog = any(),
            )
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = scBoundPackInstance(),
        )
        advanceUntilIdle()

        assertEquals(theirs, terms.captured)
    }

    @Test
    fun `a pack with no server binding is not swept`() = runTest {
        // The strictness exists because a bound pack is handed a session that logs
        // into someone's server. A pack with no binding has no server, so what its
        // owner keeps in mods/ is their own game.
        coEvery { roster.enforce(any(), any(), any()) } returns RosterVerdict(verified = false)

        val session = capturePackSession(packInstance = scBoundPackInstance(authRequirement = null))

        coVerify(exactly = 0) { roster.enforce(any(), any(), any()) }
        assertEquals(false, session?.offline)
        assertEquals(listOf<String?>(null), asked, "a licence is asked for, and no other account")
    }

    /** The game started offline as whoever the launcher showed. */
    @Test
    fun `a pack whose sign-in this build does not have is refused, online and offline`() = runTest {
        accounts = { SessionAnswer.NoProvider }
        kept = { SessionAnswer.NoProvider }
        for (need in listOf(SignInNeed("elyby"), null)) for (offlineMode in listOf(false, true)) {
            assertEquals(LaunchError.NoSuchProvider(need?.provider), refusalOf(need, offlineMode), "$need, offline mode $offlineMode")
        }
    }

    /** With any other account signed in, offline mode started a server's game for whoever asked. */
    @Test
    fun `nobody plays offline who never signed in with the provider of the pack`() = runTest {
        kept = { SessionAnswer.NoAccount("smartycraft", "SmartyCraft") }
        val missing = LaunchError.MissingAuthProvider("smartycraft", "SmartyCraft")
        assertEquals(missing, refusalOf(SignInNeed("smartycraft"), offlineMode = true))
        assertEquals(missing, refusalOf(SignInNeed("smartycraft"), offlineMode = false, askedOffline = true))

        coEvery { roster.enforce(any(), any(), any()) } returns RosterVerdict(verified = false)
        assertEquals(missing, refusalOf(SignInNeed("smartycraft"), offlineMode = false), "nor by a pack nothing vouches for")
        assertTrue(asked.isEmpty(), "and nobody is signed in for a game that gets no token")
    }

    @Test
    fun `an account that wants its sign-in again may be played offline, by its own name and with no token`() = runTest {
        accounts = { SessionAnswer.NoAccount("smartycraft", "SmartyCraft", signedInBefore = true) }
        assertEquals(LaunchError.MissingAuthProvider("smartycraft", "SmartyCraft", signedInBefore = true), refusalOf(SignInNeed("smartycraft"), offlineMode = false))

        asked.clear()
        val session = capturePackSession(packInstance = scBoundPackInstance(), offline = true)

        assertEquals("tester", session?.playerName)
        assertEquals("", session?.accessToken)
        assertEquals(true, session?.offline)
        assertTrue(asked.isEmpty())
    }

    /** A pack's own server is for a session that server can check. A place somebody pressed is tried whatever the session is. */
    @Test
    fun `a pack goes to its own server with a token to join by, and to a place named for the launch in any case`() = runTest {
        val own = scBoundPackInstance().let { it.copy(runtime = it.runtime.copy(server = "play.example.org")) }
        val pressed = LaunchTarget.World("New World")

        assertEquals(LaunchTarget.Server("play.example.org"), targetOf(own))
        assertEquals(pressed, targetOf(own, target = pressed))
        assertNull(targetOf(scBoundPackInstance()))

        assertNull(targetOf(own, offline = true), "a game with no token would only be turned away")
        assertEquals(pressed, targetOf(own, offline = true, target = pressed))
        accounts = { SessionAnswer.Failed("tester", SignInFailure.Unreachable, "connection reset") }
        assertNull(targetOf(own), "nor is one that asked for a session and got none")
    }

    /** Where the launch of [pack] sends its game. */
    private suspend fun TestScope.targetOf(pack: PackInstance, offline: Boolean = false, target: LaunchTarget? = null): LaunchTarget? {
        every { settingsService.getSettings() } returns SettingsData()
        coJustRun { packRepository.put(any()) }
        val targets = mutableListOf<LaunchTarget?>()
        coEvery {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any(), captureNullable(targets))
        } returns SpawnResult.Failed(LaunchError.NoNatives())
        newController(this).launchPackInstance(pack, offline, target)
        advanceUntilIdle()
        return targets.single()
    }

    private suspend fun TestScope.refusalOf(need: SignInNeed?, offlineMode: Boolean, askedOffline: Boolean = false): LaunchError? {
        every { settingsService.getSettings() } returns SettingsData(isOfflineMode = offlineMode)
        coJustRun { packRepository.put(any()) }
        coEvery { repairer.repairForLaunch(any(), any()) } throws IOException("nothing to repair with")
        val controller = newController(this)
        controller.launchPackInstance(scBoundPackInstance(authRequirement = need), askedOffline)
        advanceUntilIdle()
        return (controller.state.value as? LaunchState.Error)?.reason
    }

    /** The one token an unbound launch may carry is the player's own licence. */
    @Test
    fun `an unbound pack carries the Microsoft session when that provider is signed in`() = runTest {
        accounts = { SessionAnswer.Ready(SessionData(playerName = "licensed", uuid = "ms-u", accessToken = "ms-token", refreshToken = "r")) }
        every { settingsService.getSettings() } returns SettingsData()
        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        val captured = slot<SessionData>()
        coEvery {
            launcherService.launchPackClient(
                sessionData = capture(captured), manifest = any(), runtime = any(), clientRootPath = any(),
                adaptiveEnabled = any(),
                terms = any(),
                boundLaunch = any(), seal = any(), displayName = any(), onLog = any(),
            )
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = scBoundPackInstance(authRequirement = null),
        )
        advanceUntilIdle()

        assertEquals("ms-token", captured.captured.accessToken)
        assertEquals("licensed", captured.captured.playerName)
    }

    /** A pack that names nobody wants a licence, and a SmartyCraft account is none. Offline mode does not stand in for one. */
    @Test
    fun `an unbound pack is refused by name where nobody is signed in with Microsoft`() = runTest {
        for (offlineMode in listOf(false, true)) refusesUnlicensed(offlineMode)
    }

    private suspend fun TestScope.refusesUnlicensed(offlineMode: Boolean) {
        accounts = { SessionAnswer.NoAccount("microsoft") }
        kept = { SessionAnswer.NoAccount("microsoft") }
        every { settingsService.getSettings() } returns SettingsData(isOfflineMode = offlineMode)
        coJustRun { packRepository.put(any()) }

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = scBoundPackInstance(authRequirement = null),
        )
        advanceUntilIdle()

        assertEquals(
            LaunchState.Error(LaunchError.MissingAuthProvider("microsoft")), controller.state.value,
            "offline mode $offlineMode",
        )
    }

    /**
     * What a held jar kept an earlier switch or update from doing is carried out
     * here, and before the roster is read: the check has to see the instance as the
     * player's choice left it, not with a switched-off mod still loading.
     */
    @Test
    fun `a launch settles what a held file left owing before it checks the roster`() = runTest {
        capturePackSession(
            packInstance = scBoundPackInstance(),
        )

        assertEquals(listOf("settle", "roster"), steps.take(2))
    }

    /** An unbound pack is not swept, and its owner's switches still take effect. */
    @Test
    fun `an unbound launch settles what a held file left owing too`() = runTest {
        capturePackSession(
            packInstance = scBoundPackInstance(authRequirement = null),
        )

        assertEquals(listOf("settle"), steps)
    }

    @Test
    fun `a pack is held to the mods of its build, none of them included`() = runTest {
        val asked = mutableListOf<Map<String, String>?>()
        coEvery { roster.enforce(any(), captureNullable(asked), any()) } returns RosterVerdict(verified = true)
        val settingsAlone = FileManifest(files = mapOf("options.txt" to FileData(sha1 = "0a")))

        capturePackSession(
            packInstance = scBoundPackInstance().copy(installedManifest = settingsAlone),
        )
        capturePackSession(
            packInstance = scBoundPackInstance(),
        )

        assertEquals(emptyMap<String, String>(), asked.first(), "a build with no mods")
        assertNull(asked.last(), "a record from before the baseline")
    }

    @Test
    fun `an unverified instance launches with no token`() = runTest {
        // No roster on disk -- nothing vouched for what is in mods/, so the game
        // process gets a session that cannot join anything.
        coEvery { roster.enforce(any(), any(), any()) } returns RosterVerdict(verified = false)

        val session = capturePackSession(
            // The strict rule applies to a pack that declares a binding -- that is the
            // launch which would otherwise be handed a session for someone's server.
            packInstance = scBoundPackInstance(),
        )

        assertEquals("", session?.accessToken, "an unverified instance must not carry a token")
        assertEquals(true, session?.offline, "and it must be marked offline")
    }

    @Test
    fun `an unverified instance says so rather than passing for an offline launch`() = runTest {
        coEvery { roster.enforce(any(), any(), any()) } returns RosterVerdict(verified = false)
        val events = mutableListOf<LaunchLogEvent>()

        capturePackSession(
            packInstance = scBoundPackInstance(),
            events = events,
        )

        assertTrue(
            events.any { it is LaunchLogEvent.InstanceUnverified },
            "the user chose neither offline nor this; the reason needs its own event -- got $events",
        )
    }

    @Test
    fun `a refresh that could not reach the auth server drops to offline`() = runTest {
        accounts = { SessionAnswer.Failed("tester", SignInFailure.Unreachable, "connection reset") }
        val events = mutableListOf<LaunchLogEvent>()

        val session = capturePackSession(
            packInstance = scBoundPackInstance(),
            events = events,
        )

        assertEquals(LaunchLogEvent.AuthFailed("connection reset", SignInFailure.Unreachable), events.single { it is LaunchLogEvent.AuthFailed })
        assertEquals("tester", session?.playerName, "as the account of the pack, and not the one that is shown")
        assertEquals("", session?.accessToken, "a launch that never reached auth is an offline launch")
        assertEquals(true, session?.offline)
    }

    /** The question is put while the launch waits, so giving it up ends that launch, and there is nothing to report. */
    @Test
    fun `a launch given up at the code ends with no error and no game`() = runTest {
        accounts = { SessionAnswer.GivenUp }
        every { settingsService.getSettings() } returns SettingsData()
        val controller = newController(this)
        val states = mutableListOf<LaunchState>()
        val watcher = launch(UnconfinedTestDispatcher(testScheduler)) { controller.state.toList(states) }

        controller.launchPackInstance(scBoundPackInstance())
        advanceUntilIdle()
        watcher.cancel()

        assertTrue(states.none { it is LaunchState.Error }, "got $states")
        assertEquals(LaunchState.Idle, controller.state.value)
        assertNull(controller.runningPackInstanceId.value)
        coVerify(exactly = 0) {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    /** Launches a pack and returns the [SessionData] the spawn actually received. */
    private suspend fun TestScope.capturePackSession(
        packInstance: PackInstance = scBoundPackInstance(authRequirement = null),
        events: MutableList<LaunchLogEvent>? = null,
        offline: Boolean = false,
    ): SessionData? {
        every { settingsService.getSettings() } returns SettingsData()
        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        val captured = slot<SessionData>()
        coEvery {
            launcherService.launchPackClient(
                sessionData = capture(captured), manifest = any(), runtime = any(), clientRootPath = any(),
                adaptiveEnabled = any(),
                terms = any(),
                boundLaunch = any(), seal = any(), displayName = any(), onLog = any(),
            )
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }

        val controller = newController(this)
        val collectorJob = events?.let { sink -> launch { controller.events.toList(sink) } }
        controller.launchPackInstance(packInstance, offline)
        advanceUntilIdle()
        collectorJob?.cancel()
        return if (captured.isCaptured) captured.captured else null
    }

    /**
     * A stop pressed while the launch signs in is a stop. Caught with the other
     * failures, it was narrated as a session that could not be refreshed, a sticky
     * warning, and the launch went on offline towards the spawn.
     */
    @Test
    fun `stopping a launch while it signs in is not a refresh failure`() = runTest {
        accounts = { awaitCancellation() }
        every { settingsService.getSettings() } returns SettingsData()
        val events = mutableListOf<LaunchLogEvent>()
        val controller = newController(this)
        val collector = launch { controller.events.toList(events) }

        controller.launchPackInstance(
            packInstance = scBoundPackInstance(),
        )
        advanceUntilIdle()
        controller.abort()
        advanceUntilIdle()
        collector.cancel()

        assertTrue(events.none { it is LaunchLogEvent.AuthFailed || it is LaunchLogEvent.OfflineSkipAuth }, "got $events")
        coVerify(exactly = 0) {
            launcherService.launchPackClient(
                sessionData = any(), manifest = any(), runtime = any(), clientRootPath = any(),
                adaptiveEnabled = any(),
                terms = any(),
                boundLaunch = any(), seal = any(), displayName = any(), onLog = any(),
            )
        }
        assertEquals(LaunchState.Idle, controller.state.value)
    }

    /**
     * A stop lands at the launch's next suspension point, and a sign-in that answers
     * without suspending runs on to that answer. Its error went over the Idle the stop
     * had just set.
     */
    @Test
    fun `a launch stopped before its sign-in answers does not report the answer`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        lateinit var controller: LauncherController
        accounts = {
            controller.abort()
            SessionAnswer.NoAccount("smartycraft")
        }
        controller = newController(this)

        controller.launchPackInstance(
            packInstance = scBoundPackInstance(),
        )
        advanceUntilIdle()

        assertEquals(LaunchState.Idle, controller.state.value)
        assertNull(controller.runningPackInstanceId.value)
    }

    /**
     * The same stop with a launch started straight after it. The stale error landed
     * on the new launch, and an error reads as Play: a third launch could be accepted
     * while the second was still on its way to a game.
     */
    @Test
    fun `a stopped launch does not report its failure over the launch that followed`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        coEvery {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }
        val next = scBoundPackInstance(id = "i-next", authRequirement = null)
        lateinit var controller: LauncherController
        var nextAccepted = false
        accounts = { provider ->
            if (provider == "smartycraft") {
                controller.abort()
                nextAccepted = controller.launchPackInstance(next)
                SessionAnswer.NoAccount("smartycraft")
            } else {
                SessionAnswer.Ready(SessionData(playerName = "tester", uuid = "u"))
            }
        }
        controller = newController(this)
        val states = mutableListOf<LaunchState>()
        val watcher = launch(UnconfinedTestDispatcher(testScheduler)) { controller.state.toList(states) }

        controller.launchPackInstance(packInstance = scBoundPackInstance())
        advanceUntilIdle()
        watcher.cancel()

        assertTrue(nextAccepted, "the stop reopened the launcher")
        assertTrue(states.none { it is LaunchState.Error }, "got $states")
        assertEquals(LaunchState.Idle, controller.state.value, "and the launch that followed ran to its end")
        coVerify(exactly = 1) {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @Test
    fun `non-zero exit code lands in Error(ExitCode)`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()

        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 137 // SIGKILL exit code
        every { handle.terminate() } just runs
        coEvery {
            launcherService.launchPackClient(
                sessionData = any(), manifest = any(), runtime = any(), clientRootPath = any(),
                adaptiveEnabled = any(),
                terms = any(),
                boundLaunch = any(), seal = any(), displayName = any(), onLog = any(),
            )
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = scBoundPackInstance(authRequirement = null),
        )
        advanceUntilIdle()

        val state = controller.state.value
        assertIs<LaunchState.Error>(state)
        assertEquals(LaunchError.ExitCode(137), state.reason)
    }

    /**
     * The launch controls already refuse this, but a launch can also arrive from a
     * notification's relaunch or the second-factor retry. Started over an update, the
     * game read a mix of two builds.
     */
    @Test
    fun `a pack whose files are being rewritten is refused, and says why`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        val release = CompletableDeferred<Unit>()
        launch { work.during("i-sc", InstanceWork.Update) { release.await() } }
        advanceUntilIdle()

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = scBoundPackInstance(authRequirement = null),
        )
        advanceUntilIdle()

        val state = controller.state.value
        assertIs<LaunchState.Error>(state)
        assertEquals(LaunchError.InstanceBusy(InstanceWork.Update), state.reason)
        assertNull(controller.runningPackInstanceId.value, "a refused launch holds nothing")
        coVerify(exactly = 0) {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
        release.complete(Unit)
    }

    /**
     * Preparing a launch already reads the instance, so it is in use from the moment
     * the launch is accepted. Named only once the game spawned, an update started in
     * between swapped files under the check that had just vouched for them.
     */
    @Test
    fun `the pack is named as in use while its launch is still preparing`() = runTest {
        every { settingsService.getSettings() } returns SettingsData()
        val spawnMay = CompletableDeferred<Unit>()
        lateinit var controller: LauncherController
        var namedBeforeSpawn: String? = null
        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        coEvery {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } coAnswers {
            namedBeforeSpawn = controller.runningPackInstanceId.value
            spawnMay.await()
            SpawnResult.Started(handle)
        }
        coJustRun { packRepository.put(any()) }

        controller = newController(this)
        controller.launchPackInstance(
            packInstance = scBoundPackInstance(authRequirement = null),
        )
        assertEquals("i-sc", controller.runningPackInstanceId.value, "claimed as soon as the launch is accepted")
        advanceUntilIdle()
        assertEquals("i-sc", namedBeforeSpawn)

        spawnMay.complete(Unit)
        advanceUntilIdle()
        assertNull(controller.runningPackInstanceId.value)
    }

    @Test
    fun `Microsoft-routed pack launches without firing the auth gate`() = runTest {
        // A Modrinth-origin pack with no explicit requirement routes to Microsoft,
        // which this build signs nobody in with, so the pack launches offline.
        every { settingsService.getSettings() } returns SettingsData()

        val handle = gameHandle()
        coEvery { handle.awaitExit() } returns 0
        coEvery {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        } returns SpawnResult.Started(handle)
        coJustRun { packRepository.put(any()) }

        val instance = dev.hivens.packs.api.PackInstance(
            id                    = "i-mr",
            packRef               = dev.hivens.packs.api.PackReference(
                origin  = EngineSources.Modrinth,
                id      = "sodium",
                version = "1",
            ),
            displayName           = "Sodium Pack",
            instanceDirName       = "sodium-i-mr",
            createdAtEpoch        = 0L,
            cachedManifest        = dev.hivens.packs.api.CachedManifestSnapshot(
                minecraftVersion = "1.20.1",
                loaderName       = "fabric",
                loaderVersion    = "0.15",
                javaMajor        = 17,
            ),
        )
        Files.createDirectories(sandbox.resolve("instances").resolve(instance.instanceDirName))

        val controller = newController(this)
        controller.launchPackInstance(
            packInstance = instance,
        )
        advanceUntilIdle()

        assertEquals(LaunchState.Idle, controller.state.value)
        assertEquals(listOf<String?>(null), asked, "a licence is asked for")
        coVerify(exactly = 1) {
            launcherService.launchPackClient(any(), any(), any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

}
