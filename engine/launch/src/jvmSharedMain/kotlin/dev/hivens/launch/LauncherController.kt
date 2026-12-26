package dev.hivens.launch

import dev.hivens.pack.content.CarriedLibraries
import dev.hivens.packs.api.BuildContents
import dev.hivens.packs.api.PackWorks
import dev.hivens.packs.api.carried
import dev.hivens.packs.api.runsOnBy
import dev.hivens.packs.api.switches
import dev.hivens.pack.content.Switched
import java.io.IOException
import dev.hivens.pack.content.ModRoster
import dev.hivens.pack.content.OffName
import dev.hivens.pack.content.OffPacks
import dev.hivens.pack.content.PendingVariants
import dev.hivens.pack.content.RosterVerdict
import dev.hivens.core.api.interfaces.*
import dev.hivens.packs.api.PackRepository
import dev.hivens.launch.api.LaunchDefaults
import dev.hivens.packs.api.CachedManifestSnapshot
import dev.hivens.packs.api.ContentToggle
import dev.hivens.launch.LauncherLogType
import dev.hivens.accounts.provider.api.NameUuid
import dev.hivens.packs.api.PackInstance
import dev.hivens.accounts.sessions.api.GameSessions
import dev.hivens.accounts.provider.api.GameTerms
import dev.hivens.accounts.sessions.api.SessionAnswer
import dev.hivens.accounts.provider.api.SessionData
import dev.hivens.manifest.flatten
import dev.hivens.actions.ActionRing
import dev.hivens.files.DirectoryLock
import dev.hivens.launch.InstanceWorkRegistry
import dev.hivens.launch.LaunchError
import dev.hivens.launch.LaunchHandle
import dev.hivens.launch.LaunchLogEvent
import dev.hivens.launch.LaunchState
import dev.hivens.launch.PrepareStage
import dev.hivens.launch.SpawnResult
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.slf4j.MDCContext

/**
 * Every collaborator comes through the constructor, so the controller is
 * testable without the launcher's services. [dev.hivens.launcher.di.launchPipeline]
 * declares it with each parameter read from the services by type.
 *
 * Note: [appScope] is the app's scope (see [dev.hivens.launcher.di.appScope]),
 * made alongside `AppCoroutineScopeHook`, whose JVM shutdown hook cancels
 * the launcher's own work in flight. A running game is not part of that work and
 * survives it; see the hook for why, and [settleSessionForQuit] for how its
 * session is still recorded when the launcher quits around it. The launcher started next
 * finds that game by its process and goes on from there, see [followLeftGame].
 */
class LauncherController(
    /** Who a game is played as, answered by the accounts, or null where the build carries none. */
    private val sessions: () -> GameSessions?,
    private val settingsService: ISettingsService,
    private val launcherService: ILauncherService,
    private val packRepository: PackRepository,
    /** What the source of a pack does to it, asked for as it is needed. */
    private val works: PackWorks,
    /** What `mods/` of a bound pack is held to, whichever source it came from. */
    private val roster: ModRoster,
    /** How a loader unpacks the libraries its mods carry, null for one that unpacks none. */
    private val carriedBy: (loader: String?, mcVersion: String) -> CarriedLibraries?,
    private val dataDirectory: Path,
    private val appScope: CoroutineScope,
    private val work: InstanceWorkRegistry,
    /** What a game is launched with where its pack sets nothing, asked for as it is started. */
    private val launchDefaults: () -> LaunchDefaults = ::LaunchDefaults,
    /** Whether a version of Minecraft starts with no sounds, see [LaunchLogEvent.NoSounds]. */
    private val startsWithoutSounds: suspend (gameVersion: String) -> Boolean = { false },
    /** Carries out what a running game kept an earlier switch or update from doing, and answers with what is still owed. */
    private val settlePending: suspend (Path) -> List<String> = { folder -> PendingVariants.settleLocked(folder).also { OffPacks.putBackLocked(folder) } },
    /** How often a running game's time is written down: the most a launcher that dies, or a machine that goes down, loses. */
    private val playTick: Duration = 30.seconds,
    /** The clock time played is read off, one that does not jump. */
    private val nanoTime: () -> Long = System::nanoTime,
    /** The game an earlier launcher left running, by its process, null where it is over, see [GameHost.find]. */
    private val findGame: (GameProcess) -> LaunchHandle? = { null },
) : RunningPackSource {

    private val logger = LoggerFactory.getLogger(LauncherController::class.java)

    /**
     * Persists a pack instance's optional-content [toggles] and switches the
     * files on disk to match, with no network ([Switched]). [contents] is what the installed build
     * holds, which the caller has read already. Returns the updated instance for the UI to adopt.
     * Where the files could not be switched the record gets the choice it had back, and the failure is thrown.
     */
    suspend fun setOptionalMods(
        instance: PackInstance,
        contents: BuildContents,
        toggles: List<ContentToggle>,
    ): PackInstance {
        // The one field this owns, set on the record as it stands. The record the
        // caller holds was captured when the tab rendered, and an apply committing in
        // between moves the pinned version, the installed manifest and the cached one.
        // Writing the captured copy back whole restores all three to the build the
        // update had just left, so a checkbox would silently undo an update. The other
        // writers in this file do the same for the same reason.
        var before: List<ContentToggle>? = null
        val updated = packRepository.update(instance.id) {
            before = it.optionalContent
            it.copy(optionalContent = toggles)
        } ?: instance.copy(optionalContent = toggles)
        val clientDir = updated.folderIn(dataDirectory)
        val deferred = withContext(Dispatchers.IO) {
            DirectoryLock.withLock(clientDir) {
                try {
                    val _ = OffPacks.putBack(clientDir)
                    // An update that held the lock until now may have brought another build, whose files have other names.
                    val build = buildSince(instance)
                    Switched(clientDir).apply(if (build == null) contents.switches(toggles) else build.switches(build.carried(toggles)))
                } catch (e: Exception) {
                    before?.let { kept ->
                        val _ = runCatching { Switched(clientDir).apply(contents.switches(kept)) }
                        val _ = packRepository.update(instance.id) { it.copy(optionalContent = kept) }
                    }
                    throw e
                }
            }
        }
        if (deferred.isEmpty()) {
            ActionRing.record("Optional content updated: ${instance.displayName}")
        } else {
            // The selection is saved; only the on-disk flip could not land now (a
            // live holder keeps the jar -- the running game on Windows). It applies
            // on the next launch's sync, so tell the user rather than imply it took.
            ActionRing.record("${instance.displayName}: ${deferred.size} content change(s) apply after the game restarts")
        }
        return updated
    }

    /** What the build [seen] is on by now holds, or null where it is the one it was seen on. */
    private suspend fun buildSince(seen: PackInstance): BuildContents? {
        val now = packRepository.get(seen.id)?.takeIf { it.installedVersion != seen.installedVersion } ?: return null
        return works.work(now.packRef.origin)?.contents?.read(now.packRef.id, now.installedVersion)
    }

    /**
     * Fire-and-forget variant that runs the toggle persistence on the
     * shared [appScope] instead of the caller's. The Content tab's
     * `rememberCoroutineScope` is tied to the composable lifecycle, so
     * a user clicking a checkbox and immediately navigating away
     * cancelled the persistence mid-flight and the toggle silently
     * reverted on next load. The launcher-side scope outlives the UI
     * so the write always reaches disk.
     *
     * Each call carries the WHOLE selection, so a second flip made before the
     * first has landed supersedes it rather than adding to it. The scope is
     * multi-threaded, so without the sequence below the two could land in either
     * order and the older selection could be the one left on disk -- a toggle
     * the user flipped last, silently undone. Superseded calls are dropped, and
     * what is left runs one at a time per instance.
     *
     * Answers false where the choice could not be written, and the record is then as it was. A superseded
     * call answers true: how the choice ends is the later call's to say.
     */
    fun setOptionalModsAsync(
        instance: PackInstance,
        contents: BuildContents,
        toggles: List<ContentToggle>,
    ): Deferred<Boolean> {
        val latest = optionalWriteSeq.computeIfAbsent(instance.id) { AtomicLong() }.incrementAndGet()
        return appScope.async {
            optionalWriteLocks.computeIfAbsent(instance.id) { Mutex() }.withLock {
                if (optionalWriteSeq[instance.id]?.get() != latest) return@withLock true
                try {
                    val _ = setOptionalMods(instance, contents, toggles)
                    true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    logger.warn("The optional content of {} could not be switched", instance.displayName, e)
                    ActionRing.record("${instance.displayName}: the optional content could not be switched")
                    false
                }
            }
        }
    }

    /** Per-instance ordering for [setOptionalModsAsync]; see its KDoc. */
    private val optionalWriteSeq = ConcurrentHashMap<String, AtomicLong>()
    private val optionalWriteLocks = ConcurrentHashMap<String, Mutex>()

    /**
     * The pack's own `mods/` baseline as filename -> sha1, from the installed
     * manifest recorded at install and after every apply.
     *
     * An optional mod that is off sits beside its canonical name as `.disabled`;
     * it is the same bytes under another name, so both map to the same digest and
     * a toggle does not read as tampering.
     *
     * Empty for a build that brings no mods, which is as much of an answer. Null when the
     * instance predates the baseline. The caller then falls back to the roster file, which
     * is weaker, see [ModRoster.enforce].
     */
    private fun modBaseline(instance: PackInstance): Map<String, String>? {
        val flattened = instance.installedManifest?.flatten() ?: return null
        val mods = flattened.entries
            .filter { it.key.startsWith("mods/") && it.key.count { c -> c == '/' } == 1 }
        return buildMap {
            for ((path, data) in mods) {
                val name = path.removePrefix("mods/")
                val sha1 = data.sha1
                put(name, sha1)
                put(OffName.of(name), sha1)
            }
        }
    }

    /** How the loader of [instance] unpacks what its mods carry. */
    private fun carriedIn(instance: PackInstance): CarriedLibraries? =
        instance.cachedManifest?.let { carriedBy(it.loaderName, it.minecraftVersion) }

    private val _state = MutableStateFlow<LaunchState>(LaunchState.Idle)
    val state: StateFlow<LaunchState> = _state.asStateFlow()

    private val _runningPackInstanceId = MutableStateFlow<String?>(null)

    /**
     * [LaunchState] deliberately carries no target identity -- it is the shared
     * Compose-free contract and a frontend renders it without caring what was
     * launched. This is the separate question "whose files are in use right now",
     * which the settings surfaces need in order to warn about rewriting them and
     * the auto-updater needs in order to leave them alone.
     *
     * Set when a launch is accepted, not when its game spawns: preparing a launch
     * already reads the instance, and an update that started under it would swap
     * files between the check and the game reading them.
     */
    override val runningPackInstanceId: StateFlow<String?> = _runningPackInstanceId.asStateFlow()

    /**
     * Push-side log channel. The console module subscribes (its
     * `LaunchLogCollector`) and writes each event to the console in the
     * words of the language in use.
     *
     * Buffer: 256 entries, DROP_OLDEST on overflow. Forge / NeoForge
     * startup can emit hundreds of stdout lines per second; suspending
     * the launch coroutine on a full buffer would block the state
     * machine. The console module's in-memory buffer is itself capped,
     * so lossy-under-pressure semantics stay consistent across the two
     * layers.
     */
    private val _events = MutableSharedFlow<LaunchLogEvent>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val events: SharedFlow<LaunchLogEvent> = _events.asSharedFlow()

    private fun emit(event: LaunchLogEvent) {
        _events.tryEmit(event)
    }

    private fun fail(reason: LaunchError, cause: Throwable? = null) {
        _state.value = LaunchState.Error(reason, cause)
        emit(LaunchLogEvent.Error(reason))
    }

    /** Read and written under [launchLock] only. */
    private var launchJob: Job? = null
    /**
     * Tracked separately from [launchJob] so [abort] can terminate the live
     * process even after the coroutine completes the spawn step. Cleared after
     * [LaunchHandle.awaitExit] returns so a later abort() does not try to
     * terminate an already-finished process. Volatile so the abort thread sees
     * the latest write done from the launch coroutine.
     */
    @Volatile private var runningHandle: LaunchHandle? = null
    private val launchLock = Any()

    /**
     * Per-launch abort token. Each launch installs a fresh AtomicBoolean here and
     * captures it in its coroutine; [abort] flips whatever token is current. The
     * launch coroutine, parked in the process wait, checks ITS OWN captured token
     * to tell a user stop from a crash.
     *
     * Per launch rather than one shared flag, because a launch that was stopped
     * during its preparation unwinds after [abort] has already reopened the gate,
     * and a shared flag would be reset under it by the launch that followed.
     */
    @Volatile private var currentAbortToken: AtomicBoolean? = null

    /**
     * Identity of the launch that currently owns the controller's shared state --
     * [runningHandle], [_runningPackInstanceId] and [_state].
     *
     * A launch stopped while it was still preparing is cancelled, and [abort] opens
     * the gate at once, since there is no game to wait for; its coroutine unwinds
     * afterwards, possibly after the next launch has started. Each launch checks
     * that it is still the current one before touching anything shared, and
     * otherwise unwinds silently. A launch with a game running is not reopened
     * until that game exits, so this is no longer the case for a stopped game.
     */
    @Volatile private var currentLaunchTag: Any? = null

    private fun ownsController(tag: Any): Boolean = currentLaunchTag === tag

    /**
     * One accepted launch's hold on [_state], for what it writes while it prepares
     * and spawns.
     *
     * A stop during preparation cancels the launch and reopens the gate at once, but
     * the cancellation lands only at the launch's next suspension point, and it runs
     * on until then. A stage or an error written in that stretch went over Idle, or
     * over the launch that had started since. An error there reads as Play, so
     * another launch could be accepted while that one went on to spawn a game nothing
     * would track. These writes land only while this launch is the current one and
     * nobody has stopped it.
     */
    private inner class Attempt(private val tag: Any, private val abortToken: AtomicBoolean) {
        private fun holds(): Boolean = ownsController(tag) && !abortToken.get()

        fun fail(reason: LaunchError, cause: Throwable? = null) {
            synchronized(launchLock) { if (holds()) this@LauncherController.fail(reason, cause) }
        }

        /** Ends the launch as the person's own choice, which is no failure. */
        fun giveUp() {
            synchronized(launchLock) { if (holds()) _state.value = LaunchState.Idle }
        }

        fun setStage(stage: PrepareStage, progress: Float) {
            synchronized(launchLock) { if (holds()) _state.value = LaunchState.Prepare(stage, progress) }
        }
    }

    /**
     * The session of the game that is up: which launch it belongs to, what it has
     * played since it was last recorded, and what records it.
     *
     * Recorded as it goes, every [playTick], so a launcher killed or a machine gone
     * down loses the last tick and not the session. Kept outside the launch coroutine
     * because a session has two ways to end. The usual one is the process exiting,
     * when the coroutine's own tail records the rest. The other is the launcher
     * quitting with the game left running, where the tail never runs and
     * [settleSessionForQuit] records it. Every record takes what was played since the
     * one before, so none of them counts the same seconds twice.
     */
    private inner class LiveSession(
        val tag: Any,
        val record: (suspend (playedSeconds: Long) -> Unit)?,
    ) {
        private val clock = PlayClock(nanoTime(), playTick.inWholeNanoseconds)

        /** The seconds played since the last take. */
        fun take(): Long = clock.take(nanoTime())
    }

    @Volatile private var liveSession: LiveSession? = null

    /** The game that is up, for the launcher that comes after this one. */
    private val runningGame = RunningGameFile(dataDirectory)

    /**
     * Outcome of a prepare phase. [Ready] carries the path-specific spawn (and
     * an optional post-spawn hook); [Bail] means prepare already reported its
     * end through [Attempt] and the flow must stop WITHOUT overwriting it.
     */
    private sealed interface Prepared {
        class Ready(
            val spawn: suspend (onLog: (String, LauncherLogType) -> Unit) -> SpawnResult,
            /**
             * Runs once after the process spawns. [launchInternal] guards it, so it
             * never fails the launch. Returns a job to cancel when the process is
             * gone (a session-long guard), or null when it has nothing to keep.
             */
            val onSpawned: (suspend (handle: LaunchHandle) -> Job?)? = null,
            /**
             * Records seconds played, as the session goes and once more as it ends, each call with what was
             * played since the one before. Guarded like [onSpawned].
             */
            val recordPlayed: (suspend (playedSeconds: Long) -> Unit)? = null,
            /**
             * Raised by a post-spawn guard that has already called [fail] and ended the
             * process itself. The exit verdict reads it FIRST, because the exit code it
             * would otherwise judge is the one that guard produced.
             *
             * Deliberately not the abort token. With that one set, a non-zero exit is
             * read as a user-requested stop and the state goes to Idle -- which would
             * quietly erase the very error the guard raised. Per-launch by
             * construction: it lives on the value the launch coroutine holds.
             */
            val contentFailed: AtomicBoolean = AtomicBoolean(false),
            /**
             * Raised when the session guard could not be armed, or died while it
             * watched, and the game was stopped for it. Read after [contentFailed]
             * for the same reason, and per launch the same way.
             */
            val guardFailed: AtomicBoolean = AtomicBoolean(false),
        ) : Prepared

        data object Bail : Prepared
    }

    /**
     * Owns the launch state machine: the atomic
     * re-entry gate, the per-launch abort token + MDC tag, the spawn, the
     * blocking wait, the exit-code verdict, and the cancellation-vs-crash catch
     * tail. [prepare] runs the path-specific steps and returns a
     * [Prepared.Ready] to spawn or [Prepared.Bail] to stop.
     */
    private fun launchInternal(
        label: String,
        onStart: () -> Unit,
        /** Runs under the gate, once this launch is accepted, before anything else can observe it. */
        onAccepted: () -> Unit = {},
        prepare: suspend CoroutineScope.(Attempt) -> Prepared,
    ): Boolean {
        // Tag every log line for this attempt with a stable launchId so a user
        // dump can be sliced per-play-click (`grep launchId=abcd1234 *.log`).
        // MDCContext (from kotlinx-coroutines-slf4j) propagates it across every
        // dispatcher hop the flow takes, including LauncherService.
        val launchId = UUID.randomUUID().toString().take(8)
        val abortToken = AtomicBoolean(false)
        val launchTag = Any()
        val job: Job

        // The gate, the fields that identify this launch, and its job are claimed in
        // one step under the lock that [abort] also takes. Two parallel callers (a UI
        // double-click, a tray launch racing one from the Library) must not both pass
        // the gate. And the identity must not be written after the lock is released:
        // an abort in that window flipped the previous launch's token and cancelled
        // the previous job, and this launch then ran on to a game the person believed
        // they had stopped. The job is created lazily inside the lock and started
        // outside it, so the long flow never runs under the gate.
        synchronized(launchLock) {
            if (_state.value !is LaunchState.Idle &&
                _state.value !is LaunchState.Error) return false
            _state.value = LaunchState.Prepare(PrepareStage.INIT, 0.0f)
            onAccepted()
            currentAbortToken = abortToken
            currentLaunchTag = launchTag
            job = appScope.launch(MDCContext(mapOf("launchId" to launchId)), start = CoroutineStart.LAZY) {
                runLaunch(label, launchId, launchTag, abortToken, onStart, prepare)
            }
            launchJob = job
        }
        job.start()
        return true
    }

    /** The body of one accepted launch; see [launchInternal]. */
    private suspend fun CoroutineScope.runLaunch(
        label: String,
        launchId: String,
        launchTag: Any,
        abortToken: AtomicBoolean,
        onStart: () -> Unit,
        prepare: suspend CoroutineScope.(Attempt) -> Prepared,
    ) {
        val attempt = Attempt(launchTag, abortToken)
        // Local, not a field: a field would let an aborted launch's tail cancel
        // the guard of the launch that started after it -- the same shape of
        // race currentAbortToken's KDoc describes.
        var sessionGuard: Job? = null
        // The game this launch started, so a stop that interrupts the launch
        // before the wait is armed can still end it.
        var spawned: LaunchHandle? = null
        try {
            attempt.setStage(PrepareStage.INIT, 0.0f)
            onStart()
            ActionRing.record("Launching: $label (launchId=$launchId)")

            val prepared = when (val r = prepare(attempt)) {
                // prepare() already reported how it ended; stop without touching _state.
                is Prepared.Bail -> {
                    if (ownsController(launchTag)) _runningPackInstanceId.value = null
                    return
                }
                is Prepared.Ready -> r
            }

            attempt.setStage(PrepareStage.LAUNCH, 0.95f)
            ActionRing.record("Game running: $label")
            emit(LaunchLogEvent.Launching)

            when (val result = prepared.spawn { text, type -> emit(LaunchLogEvent.ProcessOutput(text, type)) }) {
                // The service maps its own failures (provisioning, spawn IO,
                // SC-binding block) to a semantic LaunchError; surface it.
                is SpawnResult.Failed -> {
                    if (ownsController(launchTag)) _runningPackInstanceId.value = null
                    attempt.fail(result.error)
                }
                is SpawnResult.Started -> {
                    if (result.agentMissing) emit(LaunchLogEvent.JoinWillFail)
                    val handle = result.handle
                    spawned = handle
                    val live = LiveSession(launchTag, prepared.recordPlayed)
                    synchronized(launchLock) {
                        if (ownsController(launchTag)) {
                            runningHandle = handle
                            liveSession = live
                            // A stop that arrived while the process was being
                            // started found no game to end. It is ended now,
                            // and the launch waits for it like any other stop.
                            if (abortToken.get()) {
                                _state.value = LaunchState.Stopping(handle)
                                val _ = runCatching { handle.terminate() }
                            } else {
                                _state.value = LaunchState.GameRunning(handle)
                            }
                        }
                    }
                    // What the hook still throws is the session guard failing to arm,
                    // since its own bookkeeping is guarded inside it. A game that may
                    // be holding a token and that nothing is watching is not one to
                    // leave running, so it is stopped, and the stop is reported as the
                    // failure it is once the process has gone. A cancellation passes.
                    prepared.onSpawned?.let { hook ->
                        try {
                            sessionGuard = hook(handle)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            logger.error("The session guard could not be armed for {}, stopping the game", label, e)
                            prepared.guardFailed.set(true)
                            val _ = runCatching { handle.terminate() }
                        }
                    }

                    // Whatever the post-spawn guard was still watching for, there is
                    // nothing left to watch it on once the process is gone.
                    // Unconditional: this one is this launch's own.
                    val exitCode = playOut(label, live, handle, onExit = { sessionGuard?.cancel() })
                    // Reads its OWN captured abortToken, never the
                    // currentAbortToken field -- see that field's KDoc.
                    settle(
                        launchTag,
                        // The watchdog ended this session. Reported now that
                        // the process is gone rather than when it was told to
                        // go: Error reads as Play, and a second game started
                        // inside the grace would share the instance with this
                        // one. Read before the exit code, which is the
                        // watchdog's own doing.
                        when {
                            prepared.contentFailed.get() -> LaunchError.ContentChangedDuringLaunch
                            prepared.guardFailed.get() -> LaunchError.Internal("session-guard")
                            exitCode != 0 && !abortToken.get() -> LaunchError.ExitCode(exitCode)
                            else -> null
                        },
                    )
                }
            }
        } catch (e: Throwable) {
            // Throwable, so an Error is wound down like an exception: caught as
            // Exception only, it skipped this and left the state on Prepare or
            // GameRunning with no launch behind it. It is still thrown on below.
            sessionGuard?.cancel()
            // A game the person asked to stop is ended whatever interrupted the
            // wait, and so is one this launch is about to lose track of through a
            // failure: the handle is forgotten below, after which no stop could
            // reach it. Not on a plain cancellation: when the launcher itself is
            // shutting down the scope is cancelled with no stop requested, and a
            // game the person chose to leave running on quit has to stay running.
            if (abortToken.get() || e !is CancellationException) spawned?.let { val _ = runCatching { it.terminate() } }
            synchronized(launchLock) {
                val mine = ownsController(launchTag)
                if (mine) {
                    runningHandle = null
                    liveSession = null
                    _runningPackInstanceId.value = null
                }
                if (e !is CancellationException) {
                    logger.error("Launch flow failed for {}", label, e)
                    if (mine) fail(LaunchError.Internal(e.message ?: ""), e)
                } else if (mine) {
                    _state.value = LaunchState.Idle
                }
            }
            if (e is Error) throw e
        }
    }

    /**
     * Waits for the game of [live] to end, writing down what is played as it goes, so a launcher that does not live to
     * see the end has lost the last tick and no more. [onExit] runs as soon as the process is gone. Answers its exit code.
     */
    private suspend fun CoroutineScope.playOut(label: String, live: LiveSession, handle: LaunchHandle, onExit: () -> Unit = {}): Int {
        val playing = live.record?.let { hook ->
            launch {
                while (true) {
                    delay(playTick)
                    val played = live.take()
                    if (played <= 0) continue
                    runCatchingUnlessStopped { hook(played) }
                        .onFailure { logger.warn("Recording the time played of {} failed", label, it) }
                }
            }
        }
        val exitCode = handle.awaitExit()
        playing?.cancelAndJoin()
        onExit()
        handle.process?.let(runningGame::clear)
        ActionRing.record("Game exited: $label (code $exitCode)")
        // Recorded before the state settles, and before anything could reopen the gate: a stop is a normal end of a
        // session and its playtime counts.
        live.record?.let { hook ->
            runCatching { hook(live.take()) }.onFailure { logger.warn("Recording the end of the session of {} failed", label, it) }
        }
        return exitCode
    }

    /**
     * Lets go of the game of the launch [tag], which is over, and says [error] of it where there is one. A newer launch
     * owns the state otherwise: this one exited into a world that has moved on and says nothing.
     */
    private fun settle(tag: Any, error: LaunchError?) {
        synchronized(launchLock) {
            if (!ownsController(tag)) return
            runningHandle = null
            liveSession = null
            // Cleared here rather than in the pack path's own exit hook: that hook is guarded and may be skipped, and "no
            // files are in use" has to be true the moment the process is gone.
            _runningPackInstanceId.value = null
            if (error != null) fail(error) else _state.value = LaunchState.Idle
        }
    }

    /**
     * Takes up the game a launcher before this one left running: its pack is the one that is played, Stop ends it, and
     * its hours go on from here. What was played with no launcher up is not known, since the machine may have slept.
     *
     * Done as the controller is made and not behind it, so nobody asks which pack is running before it is answered, and
     * the shell does not take a game that was up already for one that has just started.
     */
    private fun followLeftGame() {
        val left = runningGame.read() ?: return
        val handle = runCatching { findGame(left.process) }
            .onFailure { logger.warn("The game left running could not be looked for", it) }
            .getOrNull()
            ?: return runningGame.clear(left.process)
        val tag = Any()
        val live = LiveSession(tag, record = { secs -> recordPlayed(left.packId, secs) })
        synchronized(launchLock) {
            currentAbortToken = AtomicBoolean(false)
            currentLaunchTag = tag
            runningHandle = handle
            liveSession = live
            _runningPackInstanceId.value = left.packId
            _state.value = LaunchState.GameRunning(handle)
        }
        ActionRing.record("Game left running by an earlier launcher found: ${left.packId}")
        val _ = appScope.launch {
            val _ = playOut(left.packId, live, handle)
            settle(tag, error = null)
        }
    }

    private suspend fun recordPlayed(packId: String, secs: Long) {
        // Added onto the record as it stands (a launch wrote lastPlayed, the user may have edited it mid-session), so
        // neither write clobbers the other. Nothing is written when it is gone: an instance deleted while it ran is not
        // resurrected.
        val _ = packRepository.update(packId) { it.copy(playtimeSeconds = it.playtimeSeconds + secs) }
    }

    /**
     * The launch path: a [PackInstance] from the local Library. Re-entry guard,
     * MDC tagging, and abort semantics come from [launchInternal];
     * [preparePackLaunch] supplies the manifest resolve + pack auth + spawn
     * binding.
     *
     * It is played as the account the pack needs, asked for with [sessions]. With [offline], or in offline mode, that
     * account is not signed in and still has to be one that was: nobody plays offline without a confirmed sign-in.
     *
     * @return false when a launch was already under way and this one was refused.
     */
    fun launchPackInstance(
        packInstance: PackInstance,
        offline: Boolean = false,
    ) = launchInternal(
        label = packInstance.displayName,
        onAccepted = { _runningPackInstanceId.value = packInstance.id },
        onStart = {
            emit(LaunchLogEvent.SessionStarted(packInstance.id, packInstance.displayName))
            emit(LaunchLogEvent.AppBanner)
            // Mirror packs are public read; surfacing the offline flag here
            // would be misleading -- pack-centric Play does not need network at
            // all when cachedManifest is populated.
            emit(LaunchLogEvent.TargetServer(packInstance.displayName, offline = false))
        },
        prepare = { attempt -> preparePackLaunch(attempt, packInstance, offline) },
    )

    /**
     * Prepare phase. Skips a per-launch asset re-sync -- mirror packs are static
     * and already on disk after install:
     * - Resolves the [CachedManifestSnapshot]; when [PackInstance.cachedManifest]
     *   is null (instance predates the field) a one-time mirror fetch fills it
     *   and writes it back via [PackRepository.update].
     * - Asks the accounts for the session the pack needs right before the spawn,
     *   since one made earlier can age out in the minutes a cold mod load takes.
     * - Resolves Java from the manifest's declared major, not a version heuristic.
     *
     * [Prepared.Ready.onSpawned] bumps [PackInstance.lastPlayedEpochOrZero] after
     * a real spawn (never before -- a failed spawn must not pollute the Library's
     * recently-played sort).
     */
    private suspend fun preparePackLaunch(
        attempt: Attempt,
        packInstance: PackInstance,
        askedOffline: Boolean,
    ): Prepared {
        // Before anything reads the instance. The launch controls already say this and
        // do not offer Play, so this is the refusal for a launch that arrives some other
        // way: a notification's relaunch, a tray entry.
        work.workOn(packInstance.id)?.let { busy ->
            ActionRing.record("Pack launch ${packInstance.displayName}: refused, the instance is busy (${busy.name})")
            attempt.fail(LaunchError.InstanceBusy(busy))
            return Prepared.Bail
        }

        val settings = settingsService.getSettings()
        val offline = settings.isOfflineMode || askedOffline

        // 1. Resolve the manifest snapshot. Stored on the instance after
        // install; one-shot fetch + write-back covers instances that predate
        // the field.
        attempt.setStage(PrepareStage.SYNC, 0.2f)
        val (manifestSnapshot, refreshedInstance) = resolveOrFetchManifest(packInstance)

        // 2. Local sanity: instance directory must exist before we run a network
        // auth round. A broken instance would otherwise burn an SC login (and on
        // 2FA accounts a prompt) only to bail right after with the same error.
        val clientDir = refreshedInstance.folderIn(dataDirectory)
        if (!Files.exists(clientDir)) {
            attempt.fail(LaunchError.OfflineNoClient)
            return Prepared.Bail
        }

        // What an earlier switch or update could not do to a mod's files because the
        // game had them open. That game has exited, and nothing but a launch comes
        // round again: left alone, a mod the player switched off went on loading.
        // Before the roster check, which reads the result.
        val owed = runCatchingUnlessStopped { settlePending(clientDir) }
            .onFailure { logger.warn("Pack launch {}: pending content changes not applied", refreshedInstance.displayName, it) }
            .getOrDefault(emptyList())
        if (owed.isNotEmpty()) {
            ActionRing.record("Pack launch ${refreshedInstance.displayName}: ${owed.size} content change(s) still held open (${owed.joinToString()})")
        }

        // 3. Auth requirement: refresh the session right before spawn.
        //
        // Three ways a launch ends up without a token, and they share one rule:
        // the game process only gets a session that was earned for THIS launch.
        //
        // - Offline: the pack path used to carry the live session anyway, so an
        //   offline launch handed a working accessToken to the game -- the one
        //   launch where the token buys nothing, since there is no server to join.
        // - Unverified instance: no roster means nothing vouched for what is in
        //   mods/, and a token is exactly what an unvouched-for jar would want.
        // - A provider that gave no session: covered in openSession.
        // - No binding: the manifest names no provider. Covered below, where the token
        //   is decided.
        val provider = manifestSnapshot.authRequirement?.provider

        // 2b. Hold the instance to the pack -- but only where a token is at stake.
        // A server-bound pack is the case that matters: we are about to hand the
        // game a session that logs into someone's server, and a jar the pack never
        // named is what that session would be lent to. A pack with no binding has no
        // server and gets no token of ours, so what its owner puts in mods/ is their
        // game and none of our business.
        //
        // Held against the roster written to the instance at sync time, so it answers
        // with no network and an offline launch is covered too.
        // A pack that names nobody needs a licence, which is not under the strict rule.
        val serverBound = manifestSnapshot.authRequirement != null
        val firstLook = if (serverBound) {
            roster.enforce(clientDir, modBaseline(refreshedInstance), carriedIn(refreshedInstance))
        } else {
            RosterVerdict(verified = true)
        }
        // An instance can fall behind the pack without anyone touching it: a version
        // that could not install some entry is followed by one that can, and what it
        // skipped is still what is on disk. That reads here exactly like tampering,
        // and the launch would go on with no token and no word about why, over files
        // the launcher can simply fetch. So it fetches them and asks again.
        val verdict = if (serverBound && !firstLook.verified && !offline) {
            catchUpWithPack(attempt, clientDir, refreshedInstance, firstLook)
        } else {
            firstLook
        }
        if (verdict.mismatched.isNotEmpty()) {
            ActionRing.record(
                "Pack launch ${refreshedInstance.displayName}: ${verdict.mismatched.size} file(s) do not match the pack's own bytes",
            )
        }
        if (verdict.unreadable.isNotEmpty()) {
            ActionRing.record(
                "Pack launch ${refreshedInstance.displayName}: ${verdict.unreadable.size} file(s) could not be read to check them",
            )
        }
        if (verdict.removed.isNotEmpty()) {
            ActionRing.record(
                "Pack launch ${refreshedInstance.displayName}: removed ${verdict.removed.size} file(s) absent from the pack",
            )
            emit(LaunchLogEvent.ForeignContentRemoved(verdict.removed))
        }

        val session: SessionData
        // Of the provider the session was opened by and no other, since they say where its token is presented.
        var terms = GameTerms()
        if (offline || !verdict.verified) {
            // Offline mode says how the game runs and not who may play it, and a pack nothing vouches for gets no token.
            // Either way the account the pack needs has to be one somebody signed in to.
            val known = accountOf(attempt, provider, refreshedInstance) ?: return Prepared.Bail
            if (verdict.verified) {
                emit(LaunchLogEvent.OfflineSkipAuth)
            } else {
                ActionRing.record("Pack launch ${refreshedInstance.displayName}: unverified instance, launching without a token")
                emit(LaunchLogEvent.InstanceUnverified)
            }
            session = known.toOffline()
        } else {
            // A pack that names nobody wants the player's own licence. No other session goes to such a launch. The guards
            // above are armed by the binding, so the token would reach a game whose mods/ nobody had checked, and it is
            // not scoped to one server.
            attempt.setStage(PrepareStage.AUTH, 0.4f)
            val opened = openSession(attempt, provider, refreshedInstance, bound = serverBound) ?: return Prepared.Bail
            session = opened.session
            terms = opened.terms
        }

        // 4. The Java is the service's to pick, from what the loader declares (resolved.javaMajor):
        // the same Minecraft on another loader can need another one.
        attempt.setStage(PrepareStage.JVM, 0.7f)

        // A game with no sounds looks broken from inside, so it is told before there is one. A version that could not be
        // read is no reason to stop here: the runtime is asked for it next, and that is where it fails.
        val silent = runCatchingUnlessStopped { startsWithoutSounds(manifestSnapshot.minecraftVersion) }
            .onFailure { logger.warn("Could not read how Minecraft {} keeps its sounds", manifestSnapshot.minecraftVersion, it) }
            .getOrDefault(false)
        if (silent) emit(LaunchLogEvent.NoSounds(manifestSnapshot.minecraftVersion))

        // 5. Spawn binding handed back to launchInternal.
        val contentFailed = AtomicBoolean(false)
        val guardFailed = AtomicBoolean(false)
        return Prepared.Ready(
            contentFailed = contentFailed,
            guardFailed = guardFailed,
            spawn = { onLog ->
                pinLoaderVersion(refreshedInstance.id, manifestSnapshot, launcherService.launchPackClient(
                    sessionData          = session,
                    // The manifest's own declaration, the same one serverBound reads,
                    // so what the service is told and the guards below cannot answer
                    // the binding question two ways.
                    manifest             = manifestSnapshot,
                    runtime              = refreshedInstance.runtime.filledFrom(launchDefaults()),
                    clientRootPath       = clientDir,
                    adaptiveEnabled      = settings.adaptiveMemoryEnabled,
                    terms                = terms,
                    // Same partition the roster sweep uses, and for the same
                    // reason: a bound launch is handed a token, so the loader
                    // hooks it inherits are a way to run code beside it. Taken
                    // from the manifest's own declaration rather than the
                    // need: a pack that names nobody needs a licence, which would
                    // seal a solo pack too and cost its owner MangoHud for
                    // nothing.
                    boundLaunch      = serverBound,
                    // Agreement, not validity: a second sweep that had to remove
                    // something would report itself verified afterwards, and the
                    // thing it removed is precisely what arrived after the gate.
                    seal = if (!serverBound || !verdict.verified) null else {
                        {
                            val again = roster.enforce(clientDir, modBaseline(refreshedInstance), carriedIn(refreshedInstance))
                            val agrees = again.verified && again.removed.isEmpty() && again.blocked.isEmpty()
                            if (!agrees) {
                                ActionRing.record(
                                    "Pack launch ${refreshedInstance.displayName}: contents changed between the check and the spawn",
                                )
                            }
                            agrees
                        }
                    },
                    displayName          = refreshedInstance.displayName,
                    onLog                = onLog,
                ))
            },
            onSpawned = { handle ->
                // Armed first, for exactly the launches the seal covers. A launch that
                // got no token has nothing to lend to a jar that arrives late, and its
                // owner's `mods/` is their own business. First, because the record
                // write below used to come before it, and a write that threw left a
                // bound game running with nothing watching it.
                val guard = if (serverBound && verdict.verified) {
                    watchSessionContent(handle, clientDir, refreshedInstance, contentFailed, guardFailed)
                } else {
                    null
                }
                // The one field this owns, set on the record as it stands. The record in
                // hand was captured before the click, and preparing a launch takes long
                // enough (a sign-in, a catch-up repair) for an update or a settings edit
                // to commit meanwhile. Writing the captured copy back whole put all of
                // that back to how it was. Nothing is written when the instance is gone.
                runCatchingUnlessStopped {
                    packRepository.update(refreshedInstance.id) { it.copy(lastPlayedEpochOrZero = Instant.now().epochSecond) }
                }.onFailure { logger.warn("Could not record when {} was last played", refreshedInstance.displayName, it) }
                runCatchingUnlessStopped { handle.process?.let { runningGame.write(RunningGame(refreshedInstance.id, it)) } }
                    .onFailure { logger.warn("Could not keep which game is running", it) }
                guard
            },
            recordPlayed = { secs -> recordPlayed(refreshedInstance.id, secs) },
        )
    }

    /**
     * Records the loader version a launch resolved onto a pack that named none, and
     * hands [result] on unchanged.
     *
     * A blank version meant "the latest", asked again on every launch: the loader
     * moved under the pack with no notice, a new Forge promotion ran its installer
     * again at the next Play, and the lookup needed the network, so the pack could
     * not start offline. The first launch now settles it, and the next ones ask
     * for that version by name. A version the pack does name is left as it is,
     * including a legacy Forge build the resolver had to substitute.
     */
    private fun pinLoaderVersion(
        instanceId: String,
        manifest: CachedManifestSnapshot,
        result: SpawnResult,
    ): SpawnResult {
        val resolved = (result as? SpawnResult.Started)?.resolvedLoaderVersion?.takeIf { it.isNotBlank() }
        if (resolved != null && manifest.loaderVersion.isBlank()) {
            // Written behind the launch, not in it. The process exists by now and is not
            // yet the launch's to stop: a suspension here was a window in which a stop
            // found no game to end, cancelled the launch, and left the game running with
            // nothing holding it.
            appScope.launch {
                runCatching { packRepository.update(instanceId) { current ->
                    val cached = current.cachedManifest ?: return@update current
                    // Only onto the loader it was resolved for: the loader can be changed
                    // in the pack's settings while a first launch is still preparing.
                    val sameLoader = cached.loaderName.equals(manifest.loaderName, ignoreCase = true)
                    if (cached.loaderVersion.isNotBlank() || !sameLoader) current
                    else current.copy(cachedManifest = cached.copy(loaderVersion = resolved))
                } }.onFailure { logger.warn("Could not record the loader version {} for {}", resolved, instanceId, it) }
            }
        }
        return result
    }

    /**
     * Fetches whatever the instance is missing against its pinned build, then asks
     * the roster again and answers with the second verdict.
     *
     * Reached only when the first look already failed, so the cost lands on the
     * launches that were going to be refused anyway. The repair is measured against
     * the PINNED build rather than the source's latest, for the same reason the
     * repair button is: this brings the instance up to the build the player has, and
     * measuring against a newer one would turn a launch into an update nobody asked
     * for.
     *
     * Every failure here leaves the first verdict standing. A source that cannot be
     * reached, a build it has retired, an entry nobody may serve: none of
     * them is a reason to refuse the launch, because the launch was already going to
     * proceed unverified. What changes is only whether it needed to.
     */
    private suspend fun catchUpWithPack(
        attempt: Attempt,
        clientDir: Path,
        instance: PackInstance,
        firstLook: RosterVerdict,
    ): RosterVerdict {
        attempt.setStage(PrepareStage.SYNC, 0.25f)
        ActionRing.record(
            "Pack launch ${instance.displayName}: instance does not match the pack, fetching what is missing",
        )
        val repaired = runCatchingUnlessStopped {
            val repairer = works.work(instance.packRef.origin)?.repairer
                ?: throw IOException("the source '${instance.packRef.origin}' is not here to repair it")
            repairer.repairForLaunch(instance) { current, total, _ ->
                // The SYNC stage's own sub-range, so the bar moves during what is
                // otherwise a silent wait on a hundred-file walk.
                attempt.setStage(PrepareStage.SYNC, 0.25f + 0.25f * (if (total > 0) current.toFloat() / total else 0f))
            }
        }.onFailure {
            logger.warn("Pack launch {}: could not bring the instance in line: {}", instance.displayName, it.toString())
            ActionRing.record("Pack launch ${instance.displayName}: could not fetch what is missing (${it.message ?: "unreachable"})")
        }.getOrNull() ?: return firstLook

        if (repaired.failed.isNotEmpty()) {
            ActionRing.record(
                "Pack launch ${instance.displayName}: ${repaired.failed.size} file(s) still missing after fetching (${repaired.failed.joinToString()})",
            )
        }
        val second = roster.enforce(clientDir, modBaseline(instance), carriedIn(instance))
        if (second.verified) {
            ActionRing.record(
                "Pack launch ${instance.displayName}: brought in line with the pack, ${repaired.repaired} file(s) restored",
            )
        }
        return second
    }

    /**
     * Holds the instance to the pack for as long as anything added to `mods/` could
     * still be picked up, and ends the session if it stops matching.
     *
     * The pre-spawn seal can only speak for the instant before the process existed;
     * the loader reads `mods/` seconds later, and that gap was unwatched. See
     * [LaunchContentWatchdog] for how the window is covered and why late is safe
     * there and early is not.
     *
     * Ends the session rather than deleting what it found. The jar is open in a
     * running JVM by then, so removing it neither stops the code nor leaves a
     * working install -- what is left to do is take the session away. The instance
     * is reported as it stands, and the repair path is what puts it right.
     *
     * A watch that fails is treated like one that could not be armed: the game is
     * stopped and [guardFailed] says why. Left to the scope's handler it was a log
     * line, and the bound game ran on with nothing watching it.
     */
    private fun watchSessionContent(
        handle: LaunchHandle,
        clientDir: Path,
        instance: PackInstance,
        contentFailed: AtomicBoolean,
        guardFailed: AtomicBoolean,
    ): Job = appScope.launch {
        val baseline = modBaseline(instance)
        val carried = carriedIn(instance)
        val findings = try {
            LaunchContentWatchdog(
                clientDir = clientDir,
                read = { roster.inspect(clientDir, baseline, carried) },
            ).run()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            logger.error("The session guard for {} failed while watching, stopping the game", instance.displayName, e)
            synchronized(launchLock) {
                if (runningHandle !== handle) return@launch
                guardFailed.set(true)
                _state.value = LaunchState.Stopping(handle)
            }
            val _ = runCatching { handle.terminate() }
            return@launch
        }
        if (findings.isEmpty()) return@launch
        // The process this was armed for must still be the controller's live one.
        // An aborted launch stays parked in its blocking wait, so its guard can
        // outlive it and reach a session that started afterwards -- and end that
        // one instead, over findings about an instance nobody is playing.
        if (runningHandle !== handle) {
            logger.info("Content changed on {} after its session ended; nothing to act on", instance.displayName)
            return@launch
        }

        // Raised BEFORE the process is ended, so the exit verdict already sees it
        // when the wait returns and reports this reason instead of an exit code.
        contentFailed.set(true)
        logger.warn("Content changed after the spawn for {}: {}", instance.displayName, findings)
        ActionRing.record(
            "Pack launch ${instance.displayName}: content changed after the spawn, ending the session (${findings.size})",
        )
        // Stopping, not failed, until the process is gone. Failed reads as Play, and
        // the process has up to the termination grace left: a second launch inside
        // it put two games on one instance, one world and one log. The error is
        // raised by the launch's own tail once the game has exited, which is also
        // what emits the line the UI renders for this reason.
        synchronized(launchLock) {
            if (runningHandle === handle) _state.value = LaunchState.Stopping(handle)
        }
        val _ = runCatching { handle.terminate() }
    }

    /**
     * Returns the [CachedManifestSnapshot] for [instance], fetching
     * from the pack's source and persisting back when the on-disk value is
     * absent. The returned [PackInstance] is the (possibly updated)
     * instance the caller should use for the rest of the launch flow
     * -- never falls back to the input value silently.
     *
     * For instances without a cached manifest the fetch targets the
     * pinned version (`pinnedPackVersion` or `packRef.version`),
     * NOT the source's latest. A floating instance (both pins null)
     * picks up whatever the source currently serves, but those are
     * always created post-this-PR, so they already have a cached
     * manifest and never reach this fallback.
     */
    private suspend fun resolveOrFetchManifest(
        instance: PackInstance,
    ): Pair<CachedManifestSnapshot, PackInstance> {
        instance.runsOnBy(works)?.let { return it to instance }

        val pin = instance.installedVersion
        logger.info(
            "Pack {} has no cached manifest; asking its source for {} (pin={}) once.",
            instance.id, instance.packRef.id, pin ?: "latest",
        )
        val snapshot = works.work(instance.packRef.origin)?.contents?.read(instance.packRef.id, pin)?.runsOn
            ?: throw IOException("the source '${instance.packRef.origin}' does not say what ${instance.packRef.id} runs on")
        val refreshed = instance.copy(cachedManifest = snapshot)
        // Onto the record as it stands, for the same reason onSpawned re-reads: the
        // fetch is a network round trip, and the copy in hand may be older than it.
        runCatchingUnlessStopped {
            packRepository.update(instance.id) { it.copy(cachedManifest = snapshot) }
        }.onFailure { logger.warn("Failed to persist cachedManifest for ${instance.id}", it) }
        return snapshot to refreshed
    }

    /**
     * The session the launch of [instance] runs with, asked of the accounts: of [provider], or where it is null of whoever
     * holds a licence of the game. They may put a question to the person, and the launch waits for the answer.
     *
     * A provider that could not be reached or refused leaves the launch without a token and not without a game: a launch
     * that could not reach it is an offline one, and saying so up front beats a client that looks online until the server
     * refuses the join. Null once the launch has ended here.
     */
    private suspend fun openSession(attempt: Attempt, provider: String?, instance: PackInstance, bound: Boolean): SessionAnswer.Ready? =
        when (val answer = sessions()?.open(provider, instance.displayName) ?: SessionAnswer.NoProvider) {
            is SessionAnswer.Ready -> {
                if (bound) emit(LaunchLogEvent.AuthSucceeded(answer.session.uuid))
                answer
            }
            is SessionAnswer.Failed -> {
                emit(LaunchLogEvent.AuthFailed(answer.message, answer.cause))
                emit(LaunchLogEvent.OfflineSkipAuth)
                SessionAnswer.Ready(offlineAs(answer.name))
            }
            else -> refused(attempt, provider, instance, answer)
        }

    /** The account [instance] needs as it is kept, for a game that gets no token. Null once the launch has ended here. */
    private suspend fun accountOf(attempt: Attempt, provider: String?, instance: PackInstance): SessionData? =
        when (val answer = sessions()?.known(provider) ?: SessionAnswer.NoProvider) {
            is SessionAnswer.Ready -> answer.session
            else -> refused(attempt, provider, instance, answer)
        }

    /** Ends the launch of [instance], which nobody plays, by [answer]. */
    private fun refused(attempt: Attempt, provider: String?, instance: PackInstance, answer: SessionAnswer): Nothing? {
        when (answer) {
            is SessionAnswer.NoAccount -> {
                ActionRing.record("Pack launch ${instance.displayName}: needs an account of ${answer.provider}, none is signed in")
                attempt.fail(LaunchError.MissingAuthProvider(answer.provider, answer.name, answer.licence, answer.signedInBefore))
            }
            SessionAnswer.GivenUp -> {
                ActionRing.record("Pack launch ${instance.displayName}: given up at the second factor")
                attempt.giveUp()
            }
            else -> {
                ActionRing.record("Pack launch ${instance.displayName}: this build signs nobody in with ${provider ?: "a licence"}")
                attempt.fail(LaunchError.NoSuchProvider(provider))
            }
        }
        return null
    }

    private fun SessionData.toOffline(): SessionData = if (offline) this else offlineAs(playerName)

    /**
     * Who [name] is to a game with nothing that could join a server: vanilla offline uuid, no token, marked offline (which
     * is what puts `--userType legacy` on the command line). The uuid made from the name, rather than the online one, is
     * what makes singleplayer worlds line up with other launchers' offline mode.
     */
    private fun offlineAs(name: String): SessionData = SessionData(playerName = name, uuid = NameUuid.dashlessUuidFor(name), offline = true)

    /**
     * Stops the in-flight launch.
     *
     * With a game up, it asks the game to end and leaves the rest to the launch:
     * the state reads [LaunchState.Stopping] until the process has actually gone,
     * and the launch's own tail then records the session and settles to Idle. It
     * used to set Idle at once and cancel the launch, which reopened Play while the
     * old game had up to the termination grace left, and skipped the tail that is
     * the only writer of playtime.
     *
     * Still preparing, there is no game to wait for: the launch is cancelled and
     * the gate reopens now.
     */
    fun abort() {
        synchronized(launchLock) {
            currentAbortToken?.set(true)
            val handle = runningHandle
            if (handle != null) {
                _state.value = LaunchState.Stopping(handle)
                val _ = runCatching { handle.terminate() }
            } else {
                launchJob?.cancel()
                _state.value = LaunchState.Idle
            }
        }
    }

    /**
     * Stops the launch of [instanceId], and nothing else.
     *
     * What a pack's own control calls. A control left showing Stop after its
     * launch ended would otherwise end whichever game is running now, which is not
     * the one it names.
     */
    fun abort(instanceId: String) {
        if (_runningPackInstanceId.value == instanceId) abort()
    }

    /**
     * Records the running game's session up to now, for a launcher that is about to
     * quit and leave the game running. Its launch never reaches its own tail in that
     * case. Minutes counted here are not counted again if the game does exit first, and
     * the next launcher counts from when it finds the game, see [followLeftGame].
     */
    suspend fun settleSessionForQuit() {
        val live = liveSession ?: return
        val record = live.record ?: return
        runCatching { record(live.take()) }.onFailure { logger.warn("Recording the session before quit failed", it) }
    }

    /**
     * [runCatching] that lets a stopped launch stop. A plain one catches the
     * cancellation with everything else, and a launch stopped during that call was
     * narrated as the call failing and carried on to its next suspension point.
     */
    private inline fun <T> runCatchingUnlessStopped(block: () -> T): Result<T> =
        runCatching(block).onFailure { if (it is CancellationException) throw it }

    // Last, since it reads what is set up above.
    init {
        followLeftGame()
    }
}
