package dev.hivens.launch

import dev.hivens.jvm.AutomaticHeap
import dev.hivens.jvm.ProfilerMetrics
import dev.hivens.launch.api.loader.LoaderChoice
import dev.hivens.launch.api.loader.LoaderContribution
import dev.hivens.launch.api.loader.LoaderResolver
import dev.hivens.launch.api.loader.LoaderSetup
import dev.hivens.launch.api.loader.LoaderStart
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.launch.runtime.loader.LoadersBrought
import dev.hivens.machine.SystemMemory
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.packs.api.LaunchTarget
import dev.hivens.launch.LauncherLogType
import dev.hivens.accounts.provider.api.GameAgent
import dev.hivens.accounts.provider.api.GameTerms
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.launch.LaunchError
import dev.hivens.launch.LaunchHandle
import dev.hivens.launch.SpawnResult
import dev.hivens.redaction.Redactor
import dev.hivens.launch.EnvironmentPreparer
import dev.hivens.launch.GameCommandBuilder
import dev.hivens.launch.GameLaunch
import dev.hivens.launch.GameHost
import dev.hivens.launch.PackPrepBlocked
import dev.hivens.launch.PreparedRuntime
import dev.hivens.launch.RuntimeRequest
import dev.hivens.launch.api.loader.MojangArtifact
import dev.hivens.launch.runtime.MojangAssetIndexRef
import dev.hivens.launch.runtime.MojangDownloads
import dev.hivens.launch.runtime.MojangFlags
import dev.hivens.launch.runtime.MojangVersion
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launch.runtime.TargetArguments
import dev.hivens.launch.runtime.loader.ResolvedRuntime
import dev.hivens.services.LevelServices
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream
import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/**
 * What the launch service does around the host, with a host that records instead of
 * running a game.
 *
 * Until the JVM and the process were behind [GameHost] none of this could be reached
 * without starting a real Java: the order of the steps, what the host is asked for,
 * what a refusal at each point ends as, and when the session token stops being masked
 * in the game's output. Provisioning is replaced by a runtime fixed in advance, so
 * what is under test is the orchestration and not the network.
 */
class LauncherServiceLaunchTest {

    private val token = "session-token-0123456789abcdef"

    @BeforeTest
    fun clean() = Redactor.forgetSecrets()

    @AfterTest
    fun cleanAfter() = Redactor.forgetSecrets()

    // -- the stand-in host -----------------------------------------------------

    private class FakeHandle : LaunchHandle {
        override suspend fun awaitExit(): Int = 0
        override fun terminate() = Unit
        override val stdin: OutputStream = ByteArrayOutputStream()
    }

    private class FakeHost : GameHost {
        val requests = mutableListOf<RuntimeRequest>()
        val launches = mutableListOf<GameLaunch>()
        val workDirs = mutableListOf<Path>()
        val handle = FakeHandle()
        var onDrained: (() -> Unit)? = null
        var afterExit: (() -> Unit)? = null

        var refusePrepare: Throwable? = null
        var failStart: Throwable? = null

        /** The Java that runs, which is the one asked for unless the instance has its own. */
        var runs: (RuntimeRequest) -> Int? = { it.javaMajor }

        /** What it answers for the options its major alone cannot tell of, and what it was asked. */
        var accepts = false
        val askedOf = mutableListOf<List<String>>()

        override suspend fun prepare(request: RuntimeRequest, onLog: (String, LauncherLogType) -> Unit): PreparedRuntime {
            requests += request
            refusePrepare?.let { throw it }
            return object : PreparedRuntime {
                override val description: String = "fake-java"
                override val javaMajor: Int? = runs(request)

                override suspend fun accepts(args: List<String>): Boolean {
                    askedOf += args
                    return accepts
                }

                override fun start(
                    launch: GameLaunch,
                    workDir: Path,
                    boundLaunch: Boolean,
                    onLog: (String, LauncherLogType) -> Unit,
                    onDrained: () -> Unit,
                    afterExit: () -> Unit,
                ): LaunchHandle {
                    failStart?.let { throw it }
                    launches += launch
                    workDirs.add(workDir)
                    this@FakeHost.onDrained = onDrained
                    this@FakeHost.afterExit = afterExit
                    return handle
                }
            }
        }
    }

    // -- the service under test ------------------------------------------------

    private val root: Path = Files.createTempDirectory("nexira-launch").also { it.toFile().deleteOnExit() }
    private val clientRoot: Path = Files.createDirectories(root.resolve("instance"))

    private val resolved = ResolvedRuntime(
        libraries = emptyList(),
        clientJar = root.resolve("client.jar"),
        mainClass = "net.minecraft.launchwrapper.Launch",
        assetIndexId = "1.12",
        natives = listOf(root.resolve("lwjgl-platform-2.9.4-natives-linux.jar")),
        javaMajor = 21,
        loaderVersion = "14.23.5.2860",
    )

    /** The version file of the packs here: one of a game that takes a server and no world. */
    private val version = MojangVersion(
        assetIndex = MojangAssetIndexRef("1.12", "x", url = "u"),
        downloads = MojangDownloads(MojangArtifact(sha1 = "x")),
        mainClass = RuntimeProvisioner.VANILLA_MAIN_CLASS,
    )

    private val manifest = CachedManifestSnapshot(
        minecraftVersion = "1.12.2",
        loaderName = "forge",
        loaderVersion = "14.23.5.2860",
        javaMajor = 8,
    )

    /** The loaders the modules of a build brought: the one the pack runs on, by the name it writes itself. */
    private val brought = object : LoadersBrought {
        override fun resolver(loader: String, mcVersion: String): LoaderResolver? = null
        override fun choices(mcVersion: String): List<LoaderChoice> = all()
        override fun all(): List<LoaderChoice> = listOf(LoaderChoice("forge", "FoRGe", "test"), LoaderChoice("unheard", "Unheard", "test"), LoaderChoice("other", "Other", "test"))
        override fun contribution(loader: String, mcVersion: String): LoaderContribution = Moving(loader)
    }

    /** Two of the loaders brought run Minecraft 1.12.2 on LWJGL 3, and the one the packs here are on does not. */
    private class Moving(override val loader: String) : LoaderContribution {
        override val id: String = loader
        override val label: String = loader
        override fun movesToLwjgl3(mcVersion: String): Boolean = loader != "forge" && mcVersion == "1.12.2"
        override fun open(services: LevelServices, setup: LoaderSetup): LoaderResolver = error("nothing is opened to ask it")
    }

    private fun service(
        host: FakeHost,
        resolved: ResolvedRuntime = this.resolved,
        profiles: ProfilerProfileStore = mockk(relaxed = true),
        unpacked: Path? = null,
        preparer: EnvironmentPreparer = mockk(relaxed = true),
    ): LauncherService {
        val provisioner = mockk<RuntimeProvisioner>()
        every { provisioner.loaders } returns LoaderRegistry(brought)
        coEvery { provisioner.ensureRuntime(any(), any(), any(), any(), any()) } returns resolved
        coEvery { provisioner.targetArguments("1.12.2") } returns TargetArguments.of(version)
        val agents = mockk<AgentExtractor>(relaxed = true)
        every { agents.ensureProfilerAgent() } returns null
        every { agents.ensure(any()) } returns unpacked
        return LauncherService(
            host = host,
            envPreparer = preparer,
            commandBuilder = GameCommandBuilder(),
            runtimeProvisioner = provisioner,
            profilerStore = profiles,
            agentExtractor = agents,
            gameLogs = GameLogConfig(root),
            sharedAssetsDir = root.resolve("assets"),
            sharedLibrariesDir = root.resolve("libraries"),
        )
    }

    private suspend fun LauncherService.launch(
        runtime: InstanceRuntime = InstanceRuntime(),
        seal: (suspend () -> Boolean)? = null,
        manifest: CachedManifestSnapshot = this@LauncherServiceLaunchTest.manifest,
        said: MutableList<String> = mutableListOf(),
        adaptive: Boolean = false,
        terms: GameTerms = GameTerms(),
        token: String = this@LauncherServiceLaunchTest.token,
        target: LaunchTarget? = null,
        bound: Boolean = true,
    ): SpawnResult = launchPackClient(
        sessionData = SessionData(playerName = "Steve", uuid = "00000000000000000000000000000001", accessToken = token),
        manifest = manifest,
        runtime = runtime,
        clientRootPath = clientRoot,
        adaptiveEnabled = adaptive,
        terms = terms,
        boundLaunch = bound,
        seal = seal,
        displayName = "Test pack",
        onLog = { line, _ -> said += line },
        target = target,
    )

    // -- what the host is asked ------------------------------------------------

    @Test
    fun `the host is asked for the Java major the loader declared, with the pin`() = runTest {
        val host = FakeHost()
        service(host).launch(
            runtime = InstanceRuntime(javaPath = "/opt/pinned/bin/java"),
        )

        assertEquals(
            RuntimeRequest(
                // The loader's own declaration beats the manifest's.
                javaMajor = 21,
                pinnedJava = "/opt/pinned/bin/java",
                boundLaunch = true,
            ),
            host.requests.single(),
        )
    }

    @Test
    fun `the Java is the loader's, then the one the pack's author named, then the game's`() = runTest {
        val declared = manifest.copy(javaMajor = 17, javaDeclared = true)
        suspend fun asked(resolved: ResolvedRuntime, manifest: CachedManifestSnapshot) =
            FakeHost().also { service(it, resolved).launch(manifest = manifest) }.requests.single().javaMajor

        assertEquals(17, asked(resolved.copy(javaMajor = 8), declared), "the author goes before Mojang")
        assertEquals(21, asked(resolved, declared), "but not with a Java the game does not run on")
        assertEquals(8, asked(resolved.copy(javaMajor = 8), declared.copy(javaMajor = 11)), "nor with one there is no build of")
        assertEquals(25, asked(resolved.copy(javaMajor = 25, loaderJavaMajor = 25), declared), "the loader goes before the author")
        assertEquals(21, asked(resolved, declared.copy(javaDeclared = false)), "a reading of the version is nobody's word")
        assertEquals(8, asked(resolved.copy(javaMajor = null), manifest), "and stands in where Mojang names none")
        assertEquals(17, asked(resolved.copy(javaMajor = 16), manifest.copy(minecraftVersion = "1.17.1")), "what Mojang names 16 for runs on 17")
    }

    @Test
    fun `the game is told its loader by the name the loader writes itself, and by the id where nothing brought it`() = runTest {
        suspend fun version(manifest: CachedManifestSnapshot) =
            FakeHost().also { service(it).launch(manifest = manifest) }.launches.single().gameArgs.let { it[it.indexOf("--version") + 1] }

        assertEquals("FoRGe 1.12.2", version(manifest))
        assertEquals("absent 1.12.2", version(manifest.copy(loaderName = "absent")))
        assertEquals("Minecraft 1.12.2", version(manifest.copy(loaderName = "vanilla")))
    }

    @Test
    fun `the game is started with the launch the builder produced, in the instance directory`() = runTest {
        val host = FakeHost()
        val result = service(host).launch()

        val started = assertIs<SpawnResult.Started>(result)
        assertEquals(host.handle, started.handle)
        assertEquals("14.23.5.2860", started.resolvedLoaderVersion)

        val launch = host.launches.single()
        assertEquals("net.minecraft.launchwrapper.Launch", launch.mainClass)
        assertTrue("-cp" in launch.jvmArgs, "the classpath belongs to the JVM's options: ${launch.jvmArgs}")
        assertTrue(launch.mainClass !in launch.jvmArgs, "and the main class is not among them")
        assertEquals(listOf("--username", "Steve"), launch.gameArgs.take(2))
        assertEquals(clientRoot, host.workDirs.single())
    }

    @Test
    fun `a version that reads its assets out of the pack has them there as it starts, and is pointed at them`() = runTest {
        val sound = Files.writeString(root.resolve("object"), "click")
        val preparer = mockk<EnvironmentPreparer>(relaxed = true)
        coEvery { preparer.placeAssets(any(), any()) } coAnswers { callOriginal() }
        val host = FakeHost()

        service(host, resolved.copy(packAssets = mapOf("sound3/random/click.ogg" to sound)), preparer = preparer).launch()

        val folder = clientRoot.resolve("resources")
        assertEquals("click", Files.readString(folder.resolve("sound3/random/click.ogg")))
        assertEquals(folder.toAbsolutePath().toString(), host.launches.single().gameArgs.let { it[it.indexOf("--assetsDir") + 1] })
    }

    @Test
    fun `the game is sent to the place asked for, and starts all the same where its version has no way there`() = runTest {
        suspend fun started(target: LaunchTarget?, said: MutableList<String> = mutableListOf()): List<String> =
            FakeHost().also { service(it).launch(target = target, said = said) }.launches.single().gameArgs

        val menu = started(null)
        assertEquals(menu + listOf("--server", "10.0.0.7", "--port", "25570"), started(LaunchTarget.Server("10.0.0.7:25570")))
        val said = mutableListOf<String>()
        assertEquals(menu, started(LaunchTarget.World("New World"), said))
        assertTrue(said.any { "New World" in it }, "the console names what was not done: $said")
    }

    /** The arguments are kept as text and outlive the Java they were written for, and one it does not have stops it at the door. */
    @Test
    fun `an option the Java that runs does not have is left out and named, and the rest stay`() = runTest {
        val saved = InstanceRuntime(jvmArgs = "-XX:+UseZGC -XX:+ZGenerational -Dmine=1")
        suspend fun startedWith(major: Int?, said: MutableList<String> = mutableListOf()): List<String> {
            val host = FakeHost().apply { runs = { major } }
            service(host).launch(runtime = saved, said = said)
            return host.launches.single().jvmArgs
        }

        val said = mutableListOf<String>()
        val on17 = startedWith(17, said)
        assertTrue("-XX:+ZGenerational" !in on17 && "-XX:+UseZGC" in on17 && "-Dmine=1" in on17, "$on17")
        assertTrue(said.any { "-XX:+ZGenerational" in it }, "$said")
        assertTrue("-XX:+ZGenerational" !in startedWith(25))
        assertTrue("-XX:+ZGenerational" in startedWith(21), "the Java of the instance itself has it, whatever its pack asked for")
        assertTrue("-XX:+ZGenerational" in startedWith(null), "one that cannot be told is left what was typed for it")
    }

    /** Red Hat's Java 8 has Shenandoah and most others do not, so the Java is asked where it is named, and only there. */
    @Test
    fun `a collector that some builds of Java 8 have stays where the Java itself takes it`() = runTest {
        val unlocked = listOf("-XX:+UnlockExperimentalVMOptions", "-XX:+UseShenandoahGC")
        suspend fun startedWith(args: String, accepts: Boolean): Pair<List<String>, List<List<String>>> {
            val host = FakeHost().apply { runs = { 8 }; this.accepts = accepts }
            service(host).launch(runtime = InstanceRuntime(jvmArgs = args))
            return host.launches.single().jvmArgs to host.askedOf
        }

        val typed = "-Dmine=1 ${unlocked.joinToString(" ")} -XX:+UseZGC"
        val (taken, asked) = startedWith(typed, accepts = true)
        assertTrue(taken.containsAll(unlocked) && "-XX:+UseZGC" !in taken, "$taken")
        assertEquals(listOf(unlocked), asked, "nothing else of what was typed is tried")
        assertTrue(unlocked.last() !in startedWith(typed, accepts = false).first)
        assertEquals(emptyList(), startedWith("-XX:+UseZGC", accepts = true).second, "no build of it has that one")
    }

    @Test
    fun `a pack with no arguments of its own starts with Mojang's, on the Java they were chosen for`() = runTest {
        val zgc = "-XX:+UseZGC"
        val given = resolved.copy(mojangFlags = MojangFlags(21, listOf(zgc)))
        suspend fun started(runtime: InstanceRuntime = InstanceRuntime(), runs: Int = 21, said: MutableList<String> = mutableListOf()): List<String> {
            val host = FakeHost().apply { this.runs = { runs } }
            service(host, given).launch(runtime = runtime, said = said)
            return host.launches.single().jvmArgs
        }

        val said = mutableListOf<String>()
        val plain = started(said = said)
        assertTrue(zgc in plain && plain.any { it.startsWith("-Xmx") }, "$plain")
        assertTrue(said.any { zgc in it }, "the console names them: $said")
        assertTrue(zgc !in started(InstanceRuntime(jvmArgs = "-Dmine=1")), "what a person typed is all there is")
        assertTrue(zgc !in started(InstanceRuntime(jvmArgs = "")), "and so is none on purpose")
        assertTrue(zgc !in started(InstanceRuntime(javaPath = "/opt/java")), "a Java of the person's own may lack the collector")
        assertTrue(zgc !in started(runs = 25))
    }

    @Test
    fun `an agent the session needs and the game does not have is told of, and only where there is a token to join by`() = runTest {
        val agent = GameTerms(agents = listOf(GameAgent("theirs", "host=example.invalid") { null }))
        suspend fun missing(terms: GameTerms, unpacked: Path? = null, token: String = this@LauncherServiceLaunchTest.token) =
            assertIs<SpawnResult.Started>(service(FakeHost(), unpacked = unpacked).launch(terms = terms, token = token)).agentMissing

        assertFalse(missing(GameTerms()))
        assertFalse(missing(agent, unpacked = root.resolve("theirs.jar")))
        assertTrue(missing(agent))
        assertFalse(missing(agent, token = ""), "a game with no token joins nothing")
    }

    /** The agent is what sends the game to its provider's services, and a game with no token has skins to ask there too. */
    @Test
    fun `an offline game starts with the agents of its account`() = runTest {
        val jar = root.resolve("theirs.jar")
        val host = FakeHost()
        val _ = service(host, unpacked = jar).launch(terms = GameTerms(agents = listOf(GameAgent("theirs", "host=example.invalid") { null })), token = "")
        assertTrue("-javaagent:${jar.toAbsolutePath()}=host=example.invalid" in host.launches.single().jvmArgs, "${host.launches.single().jvmArgs}")
    }

    // -- the automatic heap ----------------------------------------------------

    /** A heap roomy enough never fills, so the peak of a light session says nothing of what the pack needs. */
    @Test
    fun `the first session, a light one, does not take the heap down`() = runTest {
        val profiles = ProfilerProfileStore(Json { ignoreUnknownKeys = true })
        val base = AutomaticHeap.compute(SystemMemory.heapBudgetMb())
        Files.writeString(profiles.metricsPath(clientRoot), Json.encodeToString(ProfilerMetrics(peakHeapMb = 600, sessionMs = 600_000)))

        val host = FakeHost()
        service(host, profiles = profiles).launch(adaptive = true)

        assertTrue("-Xmx${base}M" in host.launches.single().jvmArgs, "${host.launches.single().jvmArgs}")
        assertEquals(base, profiles.readProfile(clientRoot)?.derivedHeapMb)
    }

    /** The settings read the heap kept by the launch before, and the session since then changed it at the next one. */
    @Test
    fun `the heap shown before a launch is the one the launch passes`() = runTest {
        val profiles = ProfilerProfileStore(Json { ignoreUnknownKeys = true })
        val base = AutomaticHeap.compute(SystemMemory.heapBudgetMb())
        Files.writeString(
            profiles.metricsPath(clientRoot),
            Json.encodeToString(ProfilerMetrics(liveSetMb = 800, liveSetReliable = true, peakHeapMb = 900, sessionMs = 600_000)),
        )

        val shown = profiles.nextProfile(clientRoot, base).derivedHeapMb
        val host = FakeHost()
        service(host, profiles = profiles).launch(adaptive = true)

        assertEquals(1200, shown, "800 MB live and half as much again")
        assertTrue("-Xmx${shown}M" in host.launches.single().jvmArgs, "${host.launches.single().jvmArgs}")
    }

    // -- refusals ---------------------------------------------------------------

    @Test
    fun `a runtime the host refuses ends the launch with the reason it gave and starts nothing`() = runTest {
        val host = FakeHost().apply { refusePrepare = PackPrepBlocked(LaunchError.Internal("java-not-executable")) }

        val result = service(host).launch()

        assertEquals(SpawnResult.Failed(LaunchError.Internal("java-not-executable")), result)
        assertTrue(host.launches.isEmpty())
    }

    @Test
    fun `a seal that says the instance changed stops the launch before the host starts it`() = runTest {
        val host = FakeHost()

        val result = service(host).launch(seal = { false })

        assertEquals(SpawnResult.Failed(LaunchError.ContentChangedDuringLaunch), result)
        assertTrue(host.launches.isEmpty())
    }

    /** The loader runs it again without a look at it, so a launch with a token has it made anew, and a pack of one's own keeps it. */
    @Test
    fun `what the loader keeps of the mods is gone before a launch with a token is checked, and stays for any other`() = runTest {
        val kept = clientRoot.resolve(".kept/mods")
        val list = clientRoot.resolve("mods/list.json")
        val mod = clientRoot.resolve("mods/a.jar")
        fun lay() = listOf(kept.resolve("a.jar"), list, mod).forEach { Files.createDirectories(it.parent); Files.writeString(it, "x") }
        val runs = resolved.copy(start = LoaderStart(remade = setOf(".kept/mods", "mods/list.json", "absent")))

        lay()
        var leftAtTheCheck: List<Path>? = null
        val result = service(FakeHost(), runs).launch(seal = { leftAtTheCheck = listOf(kept, list, mod).filter { Files.exists(it) }; true })
        assertIs<SpawnResult.Started>(result)
        assertEquals(listOf(mod), leftAtTheCheck)

        lay()
        assertIs<SpawnResult.Started>(service(FakeHost(), runs).launch(bound = false))
        assertTrue(listOf(kept.resolve("a.jar"), list, mod).all { Files.exists(it) })
    }

    @Test
    fun `a launch with a token does not start over what could not be removed`() = runTest {
        val host = FakeHost()
        val outside = resolved.copy(start = LoaderStart(remade = setOf("../elsewhere")))

        assertEquals(SpawnResult.Failed(LaunchError.ContentChangedDuringLaunch), service(host, outside).launch(seal = { true }))
        assertTrue(host.launches.isEmpty())
    }

    @Test
    fun `a cancelled launch is cancelled and not reported as a failure`() = runTest {
        val host = FakeHost().apply { refusePrepare = CancellationException("the user pressed cancel") }

        assertFailsWith<CancellationException> { service(host).launch() }
    }

    /** It went on with an empty folder, and the game died as it opened its window with nothing said. A jinput alone is no LWJGL. */
    @Test
    fun `a game with no native LWJGL for this machine is refused by name before its Java is asked for`() = runTest {
        for (natives in listOf(emptyList(), listOf(root.resolve("jinput-platform-2.0.5-natives-linux.jar")))) {
            val host = FakeHost().apply { refusePrepare = IOException("asked for a Java") }
            assertEquals(SpawnResult.Failed(LaunchError.NoNatives(listOf("unheard", "other"))), service(host, resolved.copy(natives = natives)).launch())
        }
    }

    /** Named are the ones that help this pack: those that answer for its game, without the one it is on already. */
    @Test
    fun `the refusal names the loaders that move this version of the game onto LWJGL 3, and none where none does`() = runTest {
        suspend fun named(manifest: CachedManifestSnapshot): List<String> {
            val failed = assertIs<SpawnResult.Failed>(service(FakeHost(), resolved.copy(natives = emptyList())).launch(manifest = manifest))
            return assertIs<LaunchError.NoNatives>(failed.error).loaders
        }
        assertEquals(listOf("other"), named(manifest.copy(loaderName = "Unheard")))
        assertEquals(emptyList(), named(manifest.copy(minecraftVersion = "1.8.9")))
    }

    @Test
    fun `a game with nothing here to open its window with is refused by name before its Java is asked for`() = runTest {
        val host = FakeHost().apply { refusePrepare = IOException("asked for a Java") }
        assertEquals(SpawnResult.Failed(LaunchError.NoWindow), service(host, resolved.copy(hasWindow = false)).launch())
    }

    @Test
    fun `a host that cannot start the game ends as an internal failure carrying its message`() = runTest {
        val host = FakeHost().apply { failStart = IOException("cannot run program") }

        val result = service(host).launch()

        assertEquals(SpawnResult.Failed(LaunchError.Internal("cannot run program")), result)
    }

    // -- the session token --------------------------------------------------------

    @Test
    fun `the token is masked while the game may still be writing and released once it has drained`() = runTest {
        val host = FakeHost()
        service(host).launch()

        assertNotEquals(token, Redactor.redact(token), "masked from the moment the process can exist")

        host.onDrained!!.invoke()

        assertEquals(token, Redactor.redact(token), "released when both of its streams have ended")
    }

    @Test
    fun `a failed start does not leave the token masked`() = runTest {
        val host = FakeHost().apply { failStart = IOException("boom") }

        service(host).launch()

        assertEquals(token, Redactor.redact(token))
    }
}
