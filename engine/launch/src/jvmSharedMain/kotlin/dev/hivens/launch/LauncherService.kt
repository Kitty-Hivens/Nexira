package dev.hivens.launch

import dev.hivens.launch.ILauncherService
import dev.hivens.launch.runtime.loader.LoaderRegistry
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.jvm.HeapProfile
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.packs.api.LaunchTarget
import dev.hivens.launch.LauncherLogType
import dev.hivens.accounts.provider.api.GameTerms
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.jvm.AutomaticHeap
import dev.hivens.jvm.JavaFlags
import dev.hivens.files.deleteTree
import dev.hivens.files.fileOpRetry
import dev.hivens.files.resolveWithinRoot
import dev.hivens.machine.SystemMemory
import dev.hivens.launch.LaunchError
import dev.hivens.launch.SpawnResult
import dev.hivens.redaction.Redactor
import dev.hivens.launch.EarlyLoadingScreen
import dev.hivens.launch.EnvironmentPreparer
import dev.hivens.launch.GameCommandBuilder
import dev.hivens.launch.JvmHeapArgs
import dev.hivens.launch.ContentAdvisory
import dev.hivens.launch.GameHost
import dev.hivens.launch.PackPrepBlocked
import dev.hivens.launch.RuntimeRequest
import dev.hivens.machine.OS
import dev.hivens.launch.runtime.hasLwjglNatives
import dev.hivens.launch.runtime.RuntimeProvisioner
import dev.hivens.launch.runtime.loader.ResolvedRuntime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

/**
 * Implementation of the Minecraft client launch service.
 *
 * Acts as a facade, coordinating the work of [EnvironmentPreparer] (natives),
 * [RuntimeProvisioner] (the loader-resolved runtime), [GameCommandBuilder] (what
 * the game is started with) and [GameHost] (the JVM it runs on). All
 * collaborators are supplied via constructor injection so that this service can
 * be unit-tested in isolation.
 */
class LauncherService(
    private val host: GameHost,
    private val envPreparer: EnvironmentPreparer,
    private val commandBuilder: GameCommandBuilder,
    private val runtimeProvisioner: RuntimeProvisioner,
    private val profilerStore: ProfilerProfileStore,
    private val agentExtractor: AgentExtractor,
    private val gameLogs: GameLogConfig,
    private val sharedAssetsDir: Path,
    private val sharedLibrariesDir: Path,
    /** What the mods of an instance are missing, said before a spawn. */
    private val advisory: ContentAdvisory = ContentAdvisory { _, _, _ -> emptyList() },
) : ILauncherService {

    private val log = LoggerFactory.getLogger(LauncherService::class.java)

    override suspend fun launchPackClient(
        sessionData: SessionData,
        manifest: CachedManifestSnapshot,
        runtime: InstanceRuntime,
        clientRootPath: Path,
        adaptiveEnabled: Boolean,
        terms: GameTerms,
        boundLaunch: Boolean,
        seal: (suspend () -> Boolean)?,
        displayName: String,
        onLog: (String, LauncherLogType) -> Unit,
        target: LaunchTarget?,
    ): SpawnResult = try {
        val mcVersion = manifest.minecraftVersion

        // 1. Heap: pinned -> explicit value, else the machine-aware Automatic
        // baseline that the adaptive sizer refines from.
        val adaptive = resolveAdaptive(
            enabled = adaptiveApplies(adaptiveEnabled, runtime.fixedMemory),
            instanceDir = clientRootPath,
            baseMemoryMb = baselineMemory(runtime.fixedMemory, runtime.memoryMb, SystemMemory.heapBudgetMb()),
        )
        val memory = adaptive.memoryMb

        onLog("Running $displayName...", LauncherLogType.INFO)

        // 2. Canonical runtime: vanilla + loader libraries + client + assets into
        // the SHARED roots (idempotent). Resolved FIRST so the loader-declared
        // Java major can drive JDK provisioning -- same MC version on a different
        // loader needs a different JDK (Cleanroom-1.12.2 wants 25, not 8).
        val nativesDir = commandBuilder.packNativesDir(mcVersion)
        val resolved = runtimeProvisioner.ensureRuntime(
            mcVersion = mcVersion,
            loaderName = manifest.loaderName,
            loaderVersion = manifest.loaderVersion,
            progress = { current, total, file -> onLog("Runtime $current/$total: $file", LauncherLogType.INFO) },
        )

        // 2b. What the provider of the session has the game started with. Its agents go
        // in where there is a token to join by, and an offline game starts without them.
        val wanted = if (carriesSession(sessionData)) terms.agents else emptyList()
        val termAgents = wanted.mapNotNull { agent -> agentExtractor.ensure(agent)?.let { it to agent.options } }

        // 3. Java. The one the loader's build is made for first, then what the author of
        // the pack named, then Mojang's for the version, then a reading of the version.
        // Which Java that major means, and whether one has to be fetched, is the host's
        // to answer.
        val javaMajor = IJavaManager.forLaunch(mcVersion, loader = resolved.loaderJavaMajor, author = manifest.declaredJava, mojang = resolved.javaMajor)
        // Before a Java is fetched for a game that cannot start on it.
        if (!resolved.hasLwjglNatives) {
            log.error("Not starting {}: no LWJGL natives for {} {} among {}", displayName, OS.platform, OS.arch, resolved.natives.map { it.fileName })
            // The one the pack runs on already is no way out of it.
            throw PackPrepBlocked(LaunchError.NoNatives(runtimeProvisioner.loaders.movingToLwjgl3(mcVersion) - manifest.loaderName.trim().lowercase()))
        }
        if (!resolved.hasWindow) {
            log.error("Not starting {}: {} opens its window through a library that is not among {}", displayName, mcVersion, resolved.natives.map { it.fileName })
            throw PackPrepBlocked(LaunchError.NoWindow)
        }
        val prepared = host.prepare(
            RuntimeRequest(
                javaMajor = javaMajor,
                pinnedJava = runtime.javaPath,
                boundLaunch = boundLaunch,
            ),
            onLog,
        )
        val javaExec = prepared.description

        // The arguments were written for the Java the pack had then, by hand or by the builder.
        val typedArgs = runtime.jvmArgs?.split(WHITESPACE)?.filter { it.isNotEmpty() } ?: mojangArgs(resolved, runtime, prepared.javaMajor)
        if (runtime.jvmArgs == null && typedArgs.isNotEmpty()) onLog("JVM arguments of Mojang for $mcVersion: ${typedArgs.joinToString(" ")}", LauncherLogType.INFO)
        val unknownArgs = prepared.javaMajor?.let { JavaFlags.refusedBy(it, typedArgs) }.orEmpty()
        val refusedArgs = unknownArgs - prepared.acceptedOf(unknownArgs, typedArgs)
        if (refusedArgs.isNotEmpty()) {
            val left = "Left out of the JVM arguments, Java ${prepared.javaMajor} has no such option: ${refusedArgs.joinToString(" ")}"
            log.warn("{}: {}", displayName, left)
            onLog(left, LauncherLogType.WARN)
        }

        val typedHeap = JvmHeapArgs.maxIn(runtime.jvmArgs)
        if (typedHeap.isEmpty()) {
            log.info("Session initialization (pack): {}, Java: {} (major {}), Heap: {}MB", displayName, javaExec, javaMajor, memory)
        } else {
            log.info("Session initialization (pack): {}, Java: {} (major {}), Heap: {} (typed)", displayName, javaExec, javaMajor, typedHeap)
            onLog("Memory is set in the JVM arguments (${typedHeap.joinToString(" ")}), the memory setting does not apply", LauncherLogType.INFO)
        }

        // 4. Natives stay per-instance, extracted from the jars the provisioner
        // resolved from the manifest -- so the LWJGL version matches the classpath
        // for any MC version. Assets are the shared root the provisioner just
        // populated, but for a version that reads them out of the instance.
        envPreparer.prepareNativesFromManifest(clientRootPath, nativesDir, resolved.natives, rebuild = boundLaunch)
        val laidOut = if (resolved.packAssets.isEmpty()) resolved else resolved.copy(namedAssets = envPreparer.placeAssets(clientRootPath, resolved.packAssets))

        // 4a. What the mods need and do not have, said before the game is started
        // and never acted on. The loader refuses such a pack minutes later with a
        // crash that names the mod only in its report, if at all.
        warnAboutDependencies(clientRootPath, manifest.loaderName, mcVersion, onLog)

        val targetArgs = target?.let { argumentsTo(it, mcVersion, onLog) }.orEmpty()

        // 4b. The loader's loading screen, set for this launch and put back when the game
        // exits. A config that could not be written leaves the screen as the pack
        // had it, which is a risk to this launch on Wayland but no reason to
        // refuse it.
        val earlyScreen = EarlyLoadingScreen.enforced(runtime.earlyLoadingScreen)
        val restoreScreen = {
            runCatching { EarlyLoadingScreen.restore(clientRootPath) }
                .onFailure { log.warn("Could not put the config of the loading screen back for {}", displayName, it) }
            Unit
        }
        val screen = resolved.start.loadingScreen
        if (earlyScreen != null && screen != null) {
            runCatching { EarlyLoadingScreen.prepare(clientRootPath, screen, earlyScreen) }
                .onSuccess { changed ->
                    if (changed) onLog("Loader loading screen set to ${if (earlyScreen) "on" else "off"} in its config for this launch", LauncherLogType.INFO)
                }
                .onFailure {
                    log.warn("Could not set the loader loading screen for {}", displayName, it)
                    onLog("Could not write the config of the loader's loading screen: ${it.message}", LauncherLogType.WARN)
                }
        } else {
            restoreScreen()
        }

        // 5. Profile-driven command: main class / classpath / args come from the
        // resolved runtime; assets point at the shared root. A command that cannot be
        // built ends the launch with the loading screen config already written, so it
        // goes back here, as it does when the spawn itself fails.
        val command = try { commandBuilder.buildPackLaunch(
            memoryMB = memory,
            gameDir = clientRootPath,
            sharedAssetsDir = sharedAssetsDir,
            sharedLibrariesDir = sharedLibrariesDir,
            nativesDirName = nativesDir,
            versionLabel = packVersionLabel(manifest.loaderName, mcVersion),
            javaMajor = javaMajor,
            runtime = laidOut,
            session = sessionData,
            jvmArgsOverride = (typedArgs - refusedArgs.toSet()).joinToString(" "),
            terms = terms,
            restrictJvmArgs = boundLaunch,
            agentJarPath = adaptive.agentJar,
            metricsOutPath = adaptive.metricsOut,
            termAgents = termAgents,
            windowWidth = runtime.windowWidth.takeIf { runtime.windowSizeOverride },
            windowHeight = runtime.windowHeight.takeIf { runtime.windowSizeOverride },
            fullScreen = runtime.fullScreen,
            earlyLoadingScreen = earlyScreen,
            logArgs = gameLogs.argsFor(resolved.libraries),
            targetArgs = targetArgs,
        ) } catch (e: Throwable) {
            restoreScreen()
            throw e
        }

        // The game process echoes its token back in ways no log pattern predicts:
        // authlib logs it verbatim when it fails to read it as a JWT. Registered
        // before the command line is logged, and released once both of the
        // process's streams have ended, which can be after the process itself
        // when a child it started still holds them.
        val tokenMask = Redactor.registerSecret(sessionData.accessToken)

        // Last statement before the process exists: everything is provisioned,
        // the command is built, and nothing else stands between here and the
        // game reading mods/.
        val handle = try {
            // What is left of it can only be checked by making it again, so a launch with a token does not start over it.
            val clean = !boundLaunch || startAnew(clientRootPath, resolved.start.remade)
            if (seal != null && !(clean && seal())) {
                log.error("Refusing to spawn {}: the instance no longer matches the pack", displayName)
                throw PackPrepBlocked(LaunchError.ContentChangedDuringLaunch)
            }
            prepared.start(command, clientRootPath, boundLaunch, onLog, onDrained = tokenMask::close, afterExit = restoreScreen)
        } catch (e: Throwable) {
            // No game will read the config, so it goes back now.
            restoreScreen()
            tokenMask.close()
            throw e
        }
        SpawnResult.Started(handle, resolvedLoaderVersion = resolved.loaderVersion, agentMissing = termAgents.size < wanted.size)
    } catch (e: PackPrepBlocked) {
        SpawnResult.Failed(e.error)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.error("Pack launch failed for {}", displayName, e)
        SpawnResult.Failed(LaunchError.Internal(e.message ?: ""))
    }

    /** Removes [remade] of [gameDir], which the loader makes again, and answers whether all of it is gone. */
    private suspend fun startAnew(gameDir: Path, remade: Set<String>): Boolean = withContext(Dispatchers.IO) {
        remade.map { path ->
            runCatching { fileOpRetry("remake $path") { deleteTree(resolveWithinRoot(gameDir, path)) } }
                .onFailure { log.warn("Could not remove {} for the loader to make it again", path, it) }
                .isSuccess
        }.all { it }
    }

    /**
     * What Mojang starts the version with, for a pack nobody set arguments for. Only on the Java they were chosen for, and
     * only on one of the launcher's: a Java of the person's own may be a build without the collector they name.
     */
    private fun mojangArgs(resolved: ResolvedRuntime, runtime: InstanceRuntime, javaMajor: Int?): List<String> =
        resolved.mojangFlags?.takeIf { it.javaMajor == javaMajor && runtime.javaPath.isNullOrBlank() }?.args.orEmpty()

    /** The ones of [unknown] that this build of its Java has all the same, asked of it with what [typed] allows them by. */
    private suspend fun PreparedRuntime.acceptedOf(unknown: List<String>, typed: List<String>): Set<String> {
        val varying = unknown.filter(JavaFlags::variesByBuild)
        if (varying.isEmpty() || !accepts(typed.filter { it == UNLOCK_EXPERIMENTAL } + varying)) return emptySet()
        return varying.toSet()
    }

    /** What sends the game to [target] once it is up. Nothing, said in the log, where it has no way there. */
    private suspend fun argumentsTo(target: LaunchTarget, mcVersion: String, onLog: (String, LauncherLogType) -> Unit): List<String> {
        val args = runtimeProvisioner.targetArguments(mcVersion).let { withContext(Dispatchers.IO) { it.to(target) } }
        if (args.isEmpty()) {
            val where = when (target) {
                is LaunchTarget.Server -> "the server ${target.address}"
                is LaunchTarget.World -> "the world ${target.folder}"
            }
            onLog("The game opens in its menu: Minecraft $mcVersion cannot be started into $where", LauncherLogType.WARN)
        }
        return args
    }

    /**
     * One warning line per requirement a mod in `mods/` has that nothing enabled
     * meets. A scan that fails is logged and left: the check is advice, and a
     * folder the scanner cannot read is no reason to stop the launch.
     */
    private suspend fun warnAboutDependencies(clientRootPath: Path, loader: String, mcVersion: String, onLog: (String, LauncherLogType) -> Unit) {
        val lines = try {
            advisory.warnings(clientRootPath, loader, mcVersion)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Could not check the mods' dependencies in {}", clientRootPath, e)
            return
        }
        for (line in lines) onLog(line, LauncherLogType.WARN)
    }

    /**
     * Resolves heap + profiler-agent attachment for a launch. Adaptive off ->
     * static [baseMemoryMb], no agent. Adaptive on -> fold the previous session's
     * metrics into the per-instance rolling profile, derive the next heap from the
     * samples (live set when reliable, else the observed peak; keep [baseMemoryMb]
     * until data exists), persist, and attach
     * the agent so THIS session produces the next sample.
     */
    private fun resolveAdaptive(enabled: Boolean, instanceDir: Path, baseMemoryMb: Int): AdaptiveLaunch {
        if (!enabled) return AdaptiveLaunch(baseMemoryMb, null, null)

        val next = profilerStore.nextProfile(instanceDir, baseMemoryMb)
        // Consume the previous session's metrics: fold once, never re-read a stale
        // file (a session that crashed before its shutdown hook wrote leaves none).
        profilerStore.deleteMetrics(instanceDir)
        if (next != (profilerStore.readProfile(instanceDir) ?: HeapProfile())) {
            profilerStore.writeProfile(instanceDir, next.copy(updatedAtEpoch = System.currentTimeMillis()))
        }

        val agentJar = agentExtractor.ensureProfilerAgent()
        val metricsOut = if (agentJar != null) profilerStore.metricsPath(instanceDir) else null
        return AdaptiveLaunch(next.derivedHeapMb ?: baseMemoryMb, agentJar, metricsOut)
    }

    private data class AdaptiveLaunch(val memoryMb: Int, val agentJar: Path?, val metricsOut: Path?)

    /** What the game is told it is, for `--version`: the loader as it writes itself, "NeoForge 1.21.1", or its id where it has no name. */
    private fun packVersionLabel(loaderName: String, mcVersion: String): String {
        val loader = if (LoaderRegistry.isVanilla(loaderName)) "Minecraft" else runtimeProvisioner.loaders.called(loaderName)?.label ?: loaderName.trim()
        return "$loader $mcVersion"
    }

    internal companion object {
        private val WHITESPACE = Regex("\\s+")

        /** Without it a Java refuses an option it holds experimental, as one that has a backported collector may. */
        private const val UNLOCK_EXPERIMENTAL = "-XX:+UnlockExperimentalVMOptions"

        /** Whether [session] has a token a game can join a server by. An offline one has none to send. */
        internal fun carriesSession(session: SessionData): Boolean = !session.offline && session.accessToken.isNotBlank()

        /**
         * A pinned heap as the launch will use it: anything below 768 MB is bumped
         * to 1024 MB, which is the floor a modded client needs to be viable at all.
         */
        internal fun normalizeMemory(profileMb: Int): Int = if (profileMb < 768) 1024 else profileMb

        /**
         * Whether the adaptive heap sizer applies to an instance: the global signal
         * [adaptiveEnabled] (experimental master AND the adaptive toggle) must be on
         * AND the instance must not be pinned to a fixed heap.
         */
        internal fun adaptiveApplies(adaptiveEnabled: Boolean, fixedMemory: Boolean): Boolean =
            adaptiveEnabled && !fixedMemory

        /**
         * The baseline heap before any adaptive refinement. A pinned instance
         * ([fixedMemory]) keeps its explicit [profileMb] (respected as-is, even above
         * the machine ceiling -- a deliberate value is the user's call); everything
         * else uses the machine-aware [AutomaticHeap] baseline, which is also the
         * cold-start the adaptive sizer grows from. Pure.
         *
         * "Everything else" includes an instance flagged as pinned that names no
         * heap. That combination is not reachable from the UI -- pinning happens by
         * choosing a number, which is what writes one -- so a record carrying it has
         * been edited by hand, and the machine baseline is a better answer for it
         * than a stored constant was.
         */
        internal fun baselineMemory(
            fixedMemory: Boolean,
            profileMb: Int,
            systemRamMb: Int,
        ): Int = if (fixedMemory && profileMb > 0) normalizeMemory(profileMb)
                 else AutomaticHeap.compute(systemRamMb)
    }
}
