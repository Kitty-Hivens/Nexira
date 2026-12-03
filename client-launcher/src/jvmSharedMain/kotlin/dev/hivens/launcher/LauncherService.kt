package dev.hivens.launcher

import dev.hivens.core.api.interfaces.ILauncherService
import dev.hivens.core.data.CachedManifestSnapshot
import dev.hivens.core.data.HeapProfile
import dev.hivens.core.data.InstanceRuntime
import dev.hivens.core.data.LauncherLogType
import dev.hivens.core.data.RuntimePrefs
import dev.hivens.core.data.SessionData
import dev.hivens.core.jvm.AutomaticHeap
import dev.hivens.core.jvm.HeapDeriver
import dev.hivens.core.jvm.SystemMemory
import dev.hivens.core.launch.LaunchError
import dev.hivens.core.launch.SpawnResult
import dev.hivens.core.logging.Redactor
import dev.hivens.launcher.component.EarlyLoadingScreen
import dev.hivens.launcher.component.EnvironmentPreparer
import dev.hivens.launcher.component.GameCommandBuilder
import dev.hivens.launcher.component.JvmHeapArgs
import dev.hivens.launcher.instance.ContentRef
import dev.hivens.launcher.instance.DependencyIssue
import dev.hivens.launcher.instance.InstanceContentScanner
import dev.hivens.launcher.instance.dependencyIssues
import dev.hivens.launcher.launch.GameHost
import dev.hivens.launcher.launch.PackPrepBlocked
import dev.hivens.launcher.launch.RuntimeRequest
import dev.hivens.launcher.runtime.RuntimeProvisioner
import dev.hivens.launcher.runtime.loader.ResolvedLibrary
import dev.hivens.launcher.runtime.loader.ResolvedRuntime
import dev.hivens.launcher.smrt.SmrtAuthlibSwapper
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
internal class LauncherService(
    private val host: GameHost,
    private val envPreparer: EnvironmentPreparer,
    private val commandBuilder: GameCommandBuilder,
    private val runtimeProvisioner: RuntimeProvisioner,
    private val profilerStore: ProfilerProfileStore,
    private val agentExtractor: AgentExtractor,
    private val authlibSwapper: SmrtAuthlibSwapper,
    private val sharedAssetsDir: Path,
    private val sharedLibrariesDir: Path,
    /** Reads what is in `mods/`, for the dependency check before a spawn. */
    private val contentScanner: InstanceContentScanner = InstanceContentScanner(),
) : ILauncherService {

    private val log = LoggerFactory.getLogger(LauncherService::class.java)

    override suspend fun launchPackClient(
        sessionData: SessionData,
        manifest: CachedManifestSnapshot,
        runtime: InstanceRuntime,
        clientRootPath: Path,
        javaPathOverride: Path?,
        adaptiveEnabled: Boolean,
        redirectAuthHost: Boolean,
        useNetworkAgent: Boolean,
        useSmartycraftAuthLib: Boolean,
        boundLaunch: Boolean,
        seal: (suspend () -> Boolean)?,
        displayName: String,
        onLog: (String, LauncherLogType) -> Unit
    ): SpawnResult = try {
        val mcVersion = manifest.minecraftVersion
        val scBound = manifest.authRequirement?.scServerId != null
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
        val resolved = applySmrtBinding(
            manifest, sessionData, mcVersion, baseRuntime,
            swapAuthlib = useSmartycraftAuthLib && joins, onLog = onLog,
        )

        // An SC-bound join needs at least one mechanism; with neither, the vanilla
        // authlib hits Mojang and the server rejects the session. Surface it rather
        // than spawn a guaranteed-to-fail join silently. Asked of what was actually
        // produced: the agent switched on but not extracted is no mechanism either.
        val authlibAgent = if (joins && useNetworkAgent) agentExtractor.ensureAuthlibAgent() else null
        joinMechanismWarning(joins, useNetworkAgent, authlibAgent, useSmartycraftAuthLib)?.let {
            onLog(it, LauncherLogType.WARN)
        }

        // 3. Java. Major precedence: loader-resolved override -> the pack manifest's
        // own declaration (authoritative for the pack) -> Mojang's per-version field
        // (captured into the resolved runtime). The heuristic disappears here: the
        // pack ALWAYS declares its major in the manifest. Which Java that major means,
        // and whether one has to be fetched, is the host's to answer.
        val javaMajor = resolved.javaMajor ?: manifest.javaMajor
        val prepared = host.prepare(
            RuntimeRequest(
                javaMajor = javaMajor,
                pinnedJava = runtime.javaPath,
                overrideJava = javaPathOverride,
                boundLaunch = boundLaunch,
            ),
            onLog,
        )
        val javaExec = prepared.description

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
        warnAboutDependencies(clientRootPath, manifest.loaderName, onLog)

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
            jvmArgsOverride = runtime.jvmArgs,
            redirectAuthHost = redirectAuthHost,
            restrictJvmArgs = boundLaunch,
            agentJarPath = adaptive.agentJar,
            metricsOutPath = adaptive.metricsOut,
            authlibAgentJarPath = authlibAgent,
            windowWidth = runtime.windowWidth.takeIf { runtime.windowSizeOverride },
            windowHeight = runtime.windowHeight.takeIf { runtime.windowSizeOverride },
            fullScreen = runtime.fullScreen,
            earlyLoadingScreen = earlyScreen,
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
     * Applies SC-binding to a freshly provisioned pack [runtime]: returns it
     * unchanged for a non-SC pack or when [swapAuthlib] is off; otherwise
     * repoints the vanilla authlib classpath entry to SC's patched jar.
     *
     * The authlib swap is the OPT-IN fallback to the authlib-redirect agent (the
     * default mechanism, wired in [launchPackClient] / [GameCommandBuilder]); it
     * does not run unless the user enabled it. When it does run it throws
     * [PackPrepBlocked] (mapped to a [LaunchError] by the controller) if the
     * patched authlib cannot be sourced -- with the swap selected, vanilla authlib
     * is a guaranteed rejection.
     *
     * No mods are touched here. A pack carries its own mods (the open-smrt-network
     * interop included) and mod content is the sync's job, scoped to the manifest;
     * injecting a helper on top would duplicate the coremod the pack already ships.
     *
     * The patched authlib comes from the SC session's own file manifest
     * ([SessionData.fileManifest], populated by the pre-spawn re-auth), so it is
     * pulled from SC's own client distribution and nothing of SC's is rehosted. Only the resolved classpath entry is rewritten; the
     * shared `libraries/` root stays vanilla (a patched jar there would hit every
     * pack of that MC version and be reverted by the provisioner's size check).
     */
    private suspend fun applySmrtBinding(
        manifest: CachedManifestSnapshot,
        sessionData: SessionData,
        mcVersion: String,
        runtime: ResolvedRuntime,
        swapAuthlib: Boolean,
        onLog: (String, LauncherLogType) -> Unit,
    ): ResolvedRuntime {
        // SC binding covers SmartyCraft and the SC half of Both -- both expose a
        // non-null scServerId; Microsoft-only (null) needs no SC authlib.
        val scServerId = manifest.authRequirement?.scServerId ?: return runtime

        // authlib swap: opt-in fallback to the redirect agent. When selected the
        // patched jar is mandatory (vanilla authlib is a guaranteed 403).
        if (!swapAuthlib) return runtime
        val authlib = findAuthlibLibrary(runtime)
            ?: throw PackPrepBlocked(LaunchError.AuthlibUnavailable(mcVersion))
        val patched = authlibSwapper.ensurePatchedAuthlib(scServerId, sessionData.fileManifest)
            ?: throw PackPrepBlocked(LaunchError.AuthlibUnavailable(mcVersion))
        onLog("Using SmartyCraft authlib for $scServerId", LauncherLogType.INFO)
        return swapAuthlibPath(runtime, authlib, patched)
    }

    /**
     * One warning line per requirement a mod in `mods/` has that nothing enabled
     * meets. A scan that fails is logged and left: the check is advice, and a
     * folder the scanner cannot read is no reason to stop the launch.
     */
    private suspend fun warnAboutDependencies(clientRootPath: Path, loader: String, onLog: (String, LauncherLogType) -> Unit) {
        val issues = try {
            dependencyIssues(contentScanner.scanMods(clientRootPath), loader)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Could not check the mods' dependencies in {}", clientRootPath, e)
            return
        }
        for ((ref, list) in issues) for (issue in list) onLog(describeDependencyIssue(ref, issue), LauncherLogType.WARN)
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

        // 1024 == the modded-client floor normalizeMemory also enforces.
        val derived = HeapDeriver.derive(
            samples, SystemMemory.heapBudgetMb(), floorMb = 1024, current = profile.derivedHeapMb,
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
        /**
         * Whether a launch bound to a SmartyCraft server can join it: bound, and
         * carrying a session with a token. An offline session has none to send.
         */
        internal fun joinsBoundServer(scBound: Boolean, session: SessionData): Boolean =
            scBound && !session.offline && session.accessToken.isNotBlank()

        /**
         * What to tell the player when a bound join has nothing to steer it to the
         * server's auth, or null when something does. [agentJar] is the agent as it
         * was produced, not the setting: extraction can fail on a full or read-only
         * disk, and the setting then still reads as covered.
         */
        internal fun joinMechanismWarning(
            joins: Boolean,
            useNetworkAgent: Boolean,
            agentJar: Path?,
            swapAuthlib: Boolean,
        ): String? = when {
            !joins || swapAuthlib || agentJar != null -> null
            useNetworkAgent ->
                "The network agent could not be prepared and the SmartyCraft authlib is not enabled; the SC join will be rejected"
            else -> "Neither the network agent nor the SmartyCraft authlib is enabled; the SC join will be rejected"
        }

        /** The console line for one unmet requirement of the mod at [ref]. */
        internal fun describeDependencyIssue(ref: ContentRef, issue: DependencyIssue): String {
            val req = issue.requirement
            val wanted = req.ranges.joinToString(" or ")
            return when (issue) {
                is DependencyIssue.Missing ->
                    "mods/${ref.fileName} needs ${req.id}${if (wanted.isEmpty()) "" else " $wanted"}, which is not installed or is turned off"
                is DependencyIssue.WrongVersion ->
                    "mods/${ref.fileName} needs ${req.id} $wanted, the installed one is ${issue.installed.joinToString(", ")}"
            }
        }

        /** The vanilla `com.mojang:authlib` classpath entry in [runtime], or null if absent. */
        internal fun findAuthlibLibrary(runtime: ResolvedRuntime): ResolvedLibrary? =
            runtime.libraries.firstOrNull { it.coord.group == "com.mojang" && it.coord.artifact == "authlib" }

        /** [runtime] with [target]'s path repointed to [newPath]; every other entry left as-is. */
        internal fun swapAuthlibPath(runtime: ResolvedRuntime, target: ResolvedLibrary, newPath: Path): ResolvedRuntime =
            runtime.copy(libraries = runtime.libraries.map { if (it === target) it.copy(path = newPath) else it })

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
