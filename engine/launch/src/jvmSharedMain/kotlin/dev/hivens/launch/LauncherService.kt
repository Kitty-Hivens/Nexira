package dev.hivens.launch

import dev.hivens.launch.ILauncherService
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.jvm.HeapProfile
import dev.hivens.packs.api.InstanceRuntime
import dev.hivens.launch.LauncherLogType
import dev.hivens.auth.SessionData
import dev.hivens.jvm.AutomaticHeap
import dev.hivens.jvm.HeapDeriver
import dev.hivens.jvm.JavaFlags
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
        redirectAuthHost: Boolean,
        useNetworkAgent: Boolean,
        boundLaunch: Boolean,
        seal: (suspend () -> Boolean)?,
        displayName: String,
        onLog: (String, LauncherLogType) -> Unit
    ): SpawnResult = try {
        val mcVersion = manifest.minecraftVersion
        val scBound = manifest.joinsSmartyCraft
        // Whether this launch can join the server it is bound to at all. An offline
        // session carries no token, so there is no join for either mechanism below to
        // steer, and requiring one turned a launch that could still reach
        // singleplayer into a refused one.
        val joins = joinsBoundServer(scBound, sessionData)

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
        val baseRuntime = runtimeProvisioner.ensureRuntime(
            mcVersion = mcVersion,
            loaderName = manifest.loaderName,
            loaderVersion = manifest.loaderVersion,
            progress = { current, total, file -> onLog("Runtime $current/$total: $file", LauncherLogType.INFO) },
        )

        // 2b. SC binding: an SC-bound pack provisions the VANILLA authlib (sends the
        // join to Mojang -> 403 for an SC token). Two mechanisms steer it back to
        // SC: the authlib-redirect agent (default, attached at step 5 below) and
        // SC's patched authlib jar (opt-in fallback, swapped onto the classpath
        // here). No-op for Hivens-native packs. The pack's own mods (open-smrt
        // interop included) come from the sync; nothing is injected here.
        if (scBound && !joins) {
            onLog("Offline launch: the SmartyCraft join is not possible, so no authlib binding is applied", LauncherLogType.INFO)
        }
        val resolved = baseRuntime

        // An SC-bound join needs at least one mechanism; with neither, the vanilla
        // authlib hits Mojang and the server rejects the session. Surface it rather
        // than spawn a guaranteed-to-fail join silently. Asked of what was actually
        // produced: the agent switched on but not extracted is no mechanism either.
        val authlibAgent = if (joins && useNetworkAgent) agentExtractor.ensureAuthlibAgent() else null
        joinMechanismWarning(joins, useNetworkAgent, authlibAgent)?.let {
            onLog(it, LauncherLogType.WARN)
        }

        // 3. Java. The one the loader's build is made for first, then what the author of
        // the pack named, then Mojang's for the version, then a reading of the version.
        // Which Java that major means, and whether one has to be fetched, is the host's
        // to answer.
        val javaMajor = IJavaManager.forLaunch(mcVersion, loader = resolved.loaderJavaMajor, author = manifest.declaredJava, mojang = resolved.javaMajor)
        // Before a Java is fetched for a game that cannot start on it.
        if (!resolved.hasLwjglNatives) {
            log.error("Not starting {}: no LWJGL natives for {} {} among {}", displayName, OS.platform, OS.arch, resolved.natives.map { it.fileName })
            throw PackPrepBlocked(LaunchError.NoNatives)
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
        val typedArgs = runtime.jvmArgs?.split(WHITESPACE)?.filter { it.isNotEmpty() }.orEmpty()
        val refusedArgs = prepared.javaMajor?.let { JavaFlags.refusedBy(it, typedArgs) }.orEmpty()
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
        // populated.
        envPreparer.prepareNativesFromManifest(clientRootPath, nativesDir, resolved.natives, rebuild = boundLaunch)

        // 4a. What the mods need and do not have, said before the game is started
        // and never acted on. The loader refuses such a pack minutes later with a
        // crash that names the mod only in its report, if at all.
        warnAboutDependencies(clientRootPath, manifest.loaderName, mcVersion, onLog)

        // 4b. FML's loading screen, set for this launch and put back when the game
        // exits. A config that could not be written leaves the screen as the pack
        // had it, which is a risk to this launch on Wayland but no reason to
        // refuse it.
        val earlyScreen = EarlyLoadingScreen.enforced(runtime.earlyLoadingScreen)
        val restoreScreen = {
            runCatching { EarlyLoadingScreen.restore(clientRootPath) }
                .onFailure { log.warn("Could not put config/fml.toml back for {}", displayName, it) }
            Unit
        }
        if (earlyScreen != null && EarlyLoadingScreen.configurableIn(resolved)) {
            runCatching { EarlyLoadingScreen.prepare(clientRootPath, earlyScreen) }
                .onSuccess { changed ->
                    if (changed) onLog("Loader loading screen set to ${if (earlyScreen) "on" else "off"} in config/fml.toml for this launch", LauncherLogType.INFO)
                }
                .onFailure {
                    log.warn("Could not set the loader loading screen for {}", displayName, it)
                    onLog("Could not write config/fml.toml: ${it.message}", LauncherLogType.WARN)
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
            runtime = resolved,
            session = sessionData,
            jvmArgsOverride = (typedArgs - refusedArgs.toSet()).joinToString(" "),
            redirectAuthHost = redirectAuthHost,
            restrictJvmArgs = boundLaunch,
            agentJarPath = adaptive.agentJar,
            metricsOutPath = adaptive.metricsOut,
            authlibAgentJarPath = authlibAgent,
            windowWidth = runtime.windowWidth.takeIf { runtime.windowSizeOverride },
            windowHeight = runtime.windowHeight.takeIf { runtime.windowSizeOverride },
            fullScreen = runtime.fullScreen,
            earlyLoadingScreen = earlyScreen,
            logArgs = gameLogs.argsFor(resolved.libraries),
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
            if (seal != null && !seal()) {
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
        SpawnResult.Started(handle, resolvedLoaderVersion = resolved.loaderVersion)
    } catch (e: PackPrepBlocked) {
        // SC-binding step could not complete; surface the carried reason.
        SpawnResult.Failed(e.error)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.error("Pack launch failed for {}", displayName, e)
        SpawnResult.Failed(LaunchError.Internal(e.message ?: ""))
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

        val profile = profilerStore.readProfile(instanceDir) ?: HeapProfile()
        // Consume the previous session's metrics: fold once, never re-read a stale
        // file (a session that crashed before its shutdown hook wrote leaves none).
        val last = profilerStore.readMetrics(instanceDir)
        profilerStore.deleteMetrics(instanceDir)
        // Roll the previous session into the rolling window. foldSample drops zero-signal
        // records (no GC AND peak 0) so a run of them can't evict good samples and
        // collapse the heap back to the static base; reliability is filtered per-term in
        // the deriver.
        val samples = HeapDeriver.foldSample(profile.recentSamples, last, ProfilerProfileStore.SAMPLE_WINDOW)

        // 1024 == the modded-client floor normalizeMemory also enforces. Before anything was derived the heap the pack
        // ran with is the baseline, and without it one light session took the heap down to its own peak.
        val derived = HeapDeriver.derive(
            samples, SystemMemory.heapBudgetMb(), floorMb = 1024, current = profile.derivedHeapMb ?: baseMemoryMb,
        )
        if (samples != profile.recentSamples || derived != profile.derivedHeapMb) {
            profilerStore.writeProfile(
                instanceDir,
                profile.copy(
                    derivedHeapMb = derived,
                    recentSamples = samples,
                    updatedAtEpoch = System.currentTimeMillis(),
                ),
            )
        }

        val agentJar = agentExtractor.ensureProfilerAgent()
        val metricsOut = if (agentJar != null) profilerStore.metricsPath(instanceDir) else null
        return AdaptiveLaunch(derived ?: baseMemoryMb, agentJar, metricsOut)
    }

    private data class AdaptiveLaunch(val memoryMb: Int, val agentJar: Path?, val metricsOut: Path?)

    /** Display label for `--version`, e.g. "Forge 1.12.2" / "Fabric 1.20.1". */
    private fun packVersionLabel(loaderName: String, mcVersion: String): String {
        val loader = loaderName.trim().ifEmpty { "Minecraft" }.replaceFirstChar { it.uppercaseChar() }
        return "$loader $mcVersion"
    }

    internal companion object {
        private val WHITESPACE = Regex("\\s+")

        /**
         * Whether a launch bound to a SmartyCraft server can join it: bound, and
         * carrying a session with a token. An offline session has none to send.
         */
        internal fun joinsBoundServer(scBound: Boolean, session: SessionData): Boolean =
            scBound && !session.offline && session.accessToken.isNotBlank()

        /**
         * What to tell the player when a bound join has nothing to steer it to the
         * server's auth, or null when it does. [agentJar] is the agent as it was
         * produced, not the setting: extraction can fail on a full or read-only
         * disk, and the setting then still reads as covered.
         */
        internal fun joinMechanismWarning(
            joins: Boolean,
            useNetworkAgent: Boolean,
            agentJar: Path?,
        ): String? = when {
            !joins || agentJar != null -> null
            useNetworkAgent -> "The network agent could not be prepared; the SmartyCraft join will be rejected"
            else -> "The network agent is switched off; the SmartyCraft join will be rejected"
        }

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
