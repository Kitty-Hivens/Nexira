package dev.hivens.update.module

import dev.hivens.files.AtomicFiles
import dev.hivens.transfer.Digest
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.HeldPart
import dev.hivens.transfer.SkipIfPresent
import dev.hivens.transfer.Transfer
import dev.hivens.transfer.TransferEngine
import dev.hivens.transfer.rangesOwed
import dev.hivens.update.sets.GivenUp
import dev.hivens.update.sets.Layer
import dev.hivens.update.sets.LayerBlob
import dev.hivens.update.sets.SetStore
import dev.hivens.update.sets.SignedIndex
import dev.hivens.update.sets.TrustedKey
import dev.hivens.update.api.LayerState
import dev.hivens.update.api.LayerView
import dev.hivens.update.api.UpdatePhase
import dev.hivens.update.api.UpdateUrgency
import dev.hivens.update.api.UpdateView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.UnknownHostException
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readBytes
import kotlin.io.path.readText
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

private val log = LoggerFactory.getLogger("dev.hivens.update.module.UpdateRunner")

/**
 * Where the newest release the person's channel may take is published: its [version], the [bases] its assets are
 * fetched from, one per source and tried in order, its release [notes], how pressing it is ([urgency]) and the [page]
 * a person reads it on. Where it is not [builtHere] there is no build of it for this computer and nothing to fetch.
 */
data class ReleaseLocation(
    val version: String,
    val bases: List<String>,
    val notes: String? = null,
    val urgency: UpdateUrgency = UpdateUrgency.Normal,
    val page: String? = null,
    val builtHere: Boolean = true,
)

/** Waits until there is a network to try, for an update that found none rather than spending its attempts on nothing. */
fun interface NetworkWatch {
    suspend fun awaitOnline()
}

/**
 * The launcher's own update: asks where the newest release is, makes its set beside the running one from the files
 * that changed, and switches the pointer so it runs from the next start, all the while publishing what it does as
 * [state], which it also keeps in [stateFile] so a launcher started in the middle of one says where it is.
 *
 * It does not give up. Without a network it waits for one ([network]), after a failure, or where the network that came
 * reaches nothing either, it tries again later, sooner at first and then less often ([retryAfter]), and between releases it
 * asks every [checkEvery]. A cut transfer resumes
 * where it stopped and a set half made is finished from the layers it had, so a line that is bad but alive gets the
 * update in the end. Nothing of the running set is touched until the new one is whole and checked.
 *
 * [locate] answers the newest release the person's channel may take, or null where the running version is the newest:
 * the channel rule is the host's. What it names is fetched only as far as a key in [trusted] signed its index for
 * [platform].
 *
 * Where [fetchWithoutAsking] says no, a newer release stops at [UpdatePhase.Available] until the person asks for it
 * ([fetch]), and from then on it is fetched like any other, across restarts, until it is made.
 *
 * A release whose set the installed launcher gave up on stays [UpdatePhase.RolledBack], for the reason [explain] gives,
 * until there is another version or the person asks for it again ([fetch]). It is neither fetched nor switched to
 * meanwhile. [tell] is asked to tell the person of it and answers whether it could, and is not asked about one failure
 * twice, across restarts.
 */
class UpdateRunner(
    private val store: SetStore,
    private val engine: TransferEngine,
    private val trusted: List<TrustedKey>,
    private val platform: String,
    private val running: String,
    private val locate: suspend () -> ReleaseLocation?,
    private val network: NetworkWatch,
    private val stateFile: Path,
    private val clock: () -> Long = System::currentTimeMillis,
    private val checkEvery: Duration = 6.hours,
    private val retryAfter: List<Duration> = listOf(1.minutes, 5.minutes, 15.minutes, 30.minutes),
    private val fetchWithoutAsking: () -> Boolean = { true },
    private val explain: (GivenUp) -> String = { it.detail.orEmpty() },
    private val tell: (UpdatePhase.RolledBack) -> Boolean = { false },
) {
    private val restoredKept = kept()
    private val mutable = MutableStateFlow(restored(restoredKept))

    /** The version the person asked to fetch, kept across restarts. */
    @Volatile
    private var approved: String? = restoredKept?.approved

    /** The version given up on that the person was told of, kept across restarts. */
    @Volatile
    private var told: String? = restoredKept?.told

    /** The version given up on that the person asked for again, until an attempt takes it up. */
    @Volatile
    private var again: String? = null

    /** The update as it is now. */
    val state: StateFlow<UpdateView> = mutable.asStateFlow()

    private val wake = Channel<Unit>(Channel.CONFLATED)

    /** Asks now instead of at the planned time, and tries a failed update again at once. */
    fun checkNow() {
        val _ = wake.trySend(Unit)
    }

    /**
     * Fetches the release that is [UpdatePhase.Available], now and on every attempt after until it is made. One that is
     * [UpdatePhase.RolledBack] is given one more start.
     */
    fun fetch() {
        val target = state.value.target ?: return
        if (state.value.phase is UpdatePhase.RolledBack) again = target
        approved = target
        save(state.value)
        checkNow()
    }

    /** Tells of the update that was given up on, where there is one and the person was not told of it yet. */
    @Synchronized
    fun tellOfGivenUp() {
        val back = state.value.phase as? UpdatePhase.RolledBack ?: return
        if (told == back.from || !tell(back)) return
        told = back.from
        save(state.value)
    }

    /** Runs the update for as long as the caller's scope lives. */
    suspend fun run() {
        tellOfGivenUp()
        var failures = 0
        var offline = 0
        while (true) {
            val outcome = once()
            if (outcome != Outcome.Offline) offline = 0
            val wait = when (outcome) {
                Outcome.Done -> {
                    failures = 0
                    checkEvery
                }
                Outcome.Offline -> {
                    network.awaitOnline()
                    // A name may resolve where nothing can be reached, and asked at once each time that is a loop with no end.
                    if (offline++ == 0) Duration.ZERO else retryAfter[(offline - 2).coerceAtMost(retryAfter.lastIndex)]
                }
                Outcome.Failed -> retryAfter[failures.coerceAtMost(retryAfter.lastIndex)].also { failures++ }
            }
            if (wait > Duration.ZERO) {
                publish { it.copy(nextAttempt = clock() + wait.inWholeMilliseconds) }
                withTimeoutOrNull(wait) { wake.receive() }
            }
        }
    }

    internal enum class Outcome { Done, Offline, Failed }

    /** One pass: ask, fetch what changed, make the set, switch to it. */
    internal suspend fun once(): Outcome {
        // A release not built here is no target meanwhile, or it reads as one that can be had for as long as this asks.
        publish { it.copy(phase = UpdatePhase.Checking, target = it.target.takeUnless { _ -> it.phase == UpdatePhase.NotBuiltHere }, nextAttempt = null) }
        return try {
            pass()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (offline(e)) {
                log.info("update: no network, waiting for one")
                publish { it.copy(phase = UpdatePhase.WaitingForNetwork, link = null) }
                Outcome.Offline
            } else {
                log.warn("update: the attempt failed", e)
                publish { it.copy(phase = UpdatePhase.Failed(e.message ?: e.javaClass.simpleName, retrying = true), link = null) }
                Outcome.Failed
            }
        }
    }

    private suspend fun pass(): Outcome {
        val location = locate()
        val checked = clock()
        if (location == null || location.version == running) {
            publish {
                it.copy(phase = UpdatePhase.UpToDate, target = null, notes = null, urgency = UpdateUrgency.Normal, page = null, layers = emptyList(), link = null, lastChecked = checked)
            }
            return Outcome.Done
        }
        if (!location.builtHere) {
            log.info("update: {} has no build for {}", location.version, platform)
            publish {
                it.copy(phase = UpdatePhase.NotBuiltHere, target = location.version, notes = null, urgency = UpdateUrgency.Normal, page = location.page, layers = emptyList(), link = null, lastChecked = checked)
            }
            return Outcome.Done
        }
        if (again == location.version) {
            store.allowAgain(location.version)
            told = null
            again = null
        }
        store.givenUp(location.version)?.let { why ->
            publish {
                it.copy(
                    phase = UpdatePhase.RolledBack(location.version, explain(why)),
                    target = location.version,
                    notes = location.notes,
                    urgency = location.urgency,
                    page = location.page,
                    layers = emptyList(),
                    link = null,
                    lastChecked = checked,
                )
            }
            tellOfGivenUp()
            return Outcome.Done
        }
        val current = store.current()
        if (current?.index?.version == location.version) {
            publish { it.copy(phase = UpdatePhase.Ready, target = location.version, notes = location.notes, urgency = location.urgency, page = location.page, lastChecked = checked) }
            return Outcome.Done
        }
        publish { it.copy(target = location.version, notes = location.notes, urgency = location.urgency, page = location.page, lastChecked = checked) }
        if (approved != location.version && !fetchWithoutAsking()) {
            publish { it.copy(phase = UpdatePhase.Available, layers = emptyList(), link = null) }
            return Outcome.Done
        }

        val indexBytes = fetchSmall(location, GitHubReleases.indexName(platform))
        val signature = fetchSmall(location, "${GitHubReleases.indexName(platform)}.sig")
        val index = when (val opened = SignedIndex.open(indexBytes, signature, trusted, platform)) {
            is SignedIndex.Opened.Valid -> opened.index
            is SignedIndex.Opened.Refused -> {
                publish { it.copy(phase = UpdatePhase.Failed(opened.reason, retrying = true)) }
                return Outcome.Failed
            }
        }

        val kept = index.layers.filter { layer -> current?.layer(layer.id)?.sha256 == layer.sha256 }.map { it.id }.toSet()
        val owed = index.layers.filter { it.id !in kept }
        val held = owed.associate { layer -> layer.id to current?.let { LayerBlob.held(layer, it) }.orEmpty().map { HeldPart(it.offset, it.size, it.file) } }
        val tally = Tally(
            owed.associate { layer ->
                val parts = held.getValue(layer.id)
                layer.id to if (parts.isEmpty()) layer.assetSize else rangesOwed(layer.size, parts).sumOf { it.last - it.first + 1 }
            },
        )
        val meter = LinkMeter(clock)
        publish {
            it.copy(
                phase = tally.phase(),
                layers = index.layers.map { layer ->
                    LayerView(
                        id = layer.id,
                        state = if (layer.id in kept) LayerState.Kept else LayerState.Waiting,
                        size = tally.size(layer.id),
                        done = 0L,
                        patch = !held[layer.id].isNullOrEmpty(),
                    )
                },
            )
        }

        val made = store.assemble(
            index = index,
            indexBytes = indexBytes,
            signature = signature,
            fetch = { layer, into -> fetchLayer(location, layer, held.getValue(layer.id), into, tally, meter) },
            onLayer = { layer, _ ->
                tally.finish(layer.id)
                publish { view -> view.copy(layers = view.layers.map { if (it.id == layer.id && it.state != LayerState.Kept) it.copy(state = LayerState.Done, done = it.size) else it }) }
            },
        )
        publish { it.copy(phase = UpdatePhase.Assembling, link = null) }
        store.switchTo(made.name)
        store.prune(index, running)
        publish { it.copy(phase = UpdatePhase.Ready) }
        log.info("update: {} is made and runs from the next start", index.version)
        return Outcome.Done
    }

    private suspend fun fetchLayer(location: ReleaseLocation, layer: Layer, held: List<HeldPart>, into: Path, tally: Tally, meter: LinkMeter) {
        publish { view -> view.copy(layers = view.layers.map { if (it.id == layer.id) it.copy(state = LayerState.Fetching, source = host(location.bases.first())) else it }) }
        engine.fetch(
            Transfer(
                url = "${location.bases.first()}/${layer.asset}",
                dest = into,
                expect = Digest(DigestAlgorithm.SHA256, layer.assetSha256),
                size = layer.assetSize,
                mirrors = location.bases.drop(1).map { "$it/${layer.asset}" },
                skip = SkipIfPresent.ByDigest,
                held = held,
            ),
        ) { done, size ->
            val phase = tally.at(layer.id, done, size)
            meter.at(phase.done)
            publish { view ->
                view.copy(
                    phase = phase,
                    layers = view.layers.map { if (it.id == layer.id) it.copy(size = size, done = done) else it },
                    link = meter.view(phase.total - phase.done),
                )
            }
        }
        publish { view -> view.copy(layers = view.layers.map { if (it.id == layer.id) it.copy(state = LayerState.Unpacking) else it }) }
    }

    /**
     * How much of each layer has to come over the network and how much has. A size can change on the way: a layer
     * planned by its missing files comes whole from a host that serves no ranges.
     */
    private class Tally(private val sizes: Map<String, Long>) {
        private val owed = HashMap(sizes)
        private val done = HashMap<String, Long>()

        fun size(layer: String): Long = sizes[layer] ?: 0L

        @Synchronized
        fun at(layer: String, arrived: Long, size: Long): UpdatePhase.Fetching {
            owed[layer] = size
            done[layer] = arrived
            return phase()
        }

        @Synchronized
        fun finish(layer: String) {
            owed[layer]?.let { done[layer] = it }
        }

        @Synchronized
        fun phase(): UpdatePhase.Fetching = UpdatePhase.Fetching(done.values.sum(), owed.values.sum())
    }

    /** A small file of the release, its index or the index's signature, from the first source that has it. */
    private suspend fun fetchSmall(location: ReleaseLocation, name: String): ByteArray {
        val dest = Files.createDirectories(store.downloads).resolve(name)
        engine.fetch(
            Transfer(
                url = "${location.bases.first()}/$name",
                dest = dest,
                mirrors = location.bases.drop(1).map { "$it/$name" },
                skip = SkipIfPresent.Never,
            ),
        )
        return dest.readBytes().also { Files.deleteIfExists(dest) }
    }

    /** Sets the state to [change] of it, and keeps what outlives a restart in [stateFile] where that changed. */
    private fun publish(change: (UpdateView) -> UpdateView) {
        var before: UpdateView? = null
        mutable.update { now -> before = now; change(now) }
        val after = mutable.value
        if (before?.let(::kept) != kept(after)) save(after)
    }

    private fun kept(view: UpdateView) = Kept(
        target = view.target,
        notes = view.notes,
        phase = phaseName(view.phase),
        reason = when (val phase = view.phase) {
            is UpdatePhase.Failed -> phase.reason
            is UpdatePhase.RolledBack -> phase.reason
            else -> null
        },
        lastChecked = view.lastChecked,
        nextAttempt = view.nextAttempt,
        approved = approved,
        told = told,
        urgency = when (view.urgency) {
            UpdateUrgency.Normal -> null
            UpdateUrgency.Critical -> CRITICAL
            is UpdateUrgency.Mandatory -> MANDATORY
        },
        mandatoryReason = (view.urgency as? UpdateUrgency.Mandatory)?.reason,
        page = view.page,
    )

    private fun save(view: UpdateView) {
        runCatching { AtomicFiles.writeString(stateFile, json.encodeToString(Kept.serializer(), kept(view))) }
            .onFailure { log.warn("update: could not keep the update's state in {}", stateFile, it) }
    }

    private fun kept(): Kept? =
        if (stateFile.exists()) runCatching { json.decodeFromString(Kept.serializer(), stateFile.readText()) }.getOrNull() else null

    /**
     * What [kept] says, as the state a launcher starts with: a fetch cut by a restart resumes, so it reads as asking
     * again, and a release still waiting for the person's word, or not built here, is shown as that at once. A release
     * that was ready and given up on by the start since is known from its set, whatever was kept.
     */
    private fun restored(kept: Kept?): UpdateView {
        val target = kept?.target?.takeIf { it != running }
        val givenUp = target?.let { version -> store.givenUp(version)?.let { UpdatePhase.RolledBack(version, explain(it)) } }
        val readyAndKept = kept?.phase == "Ready" && target != null && store.current()?.index?.version == target
        val phase = when {
            givenUp != null -> givenUp
            readyAndKept -> UpdatePhase.Ready
            kept?.phase == "Available" && target != null -> UpdatePhase.Available
            kept?.phase == "NotBuiltHere" && target != null -> UpdatePhase.NotBuiltHere
            kept?.phase == "Failed" -> UpdatePhase.Failed(kept.reason.orEmpty(), retrying = true)
            else -> UpdatePhase.Checking
        }
        return UpdateView(
            running = running,
            phase = phase,
            target = target,
            notes = kept?.notes?.takeIf { target != null },
            urgency = when (kept?.urgency?.takeIf { target != null }) {
                CRITICAL -> UpdateUrgency.Critical
                MANDATORY -> UpdateUrgency.Mandatory(kept.mandatoryReason)
                else -> UpdateUrgency.Normal
            },
            page = kept?.page?.takeIf { target != null },
            lastChecked = kept?.lastChecked,
            nextAttempt = kept?.nextAttempt,
        )
    }

    @Serializable
    private data class Kept(
        val target: String? = null,
        val notes: String? = null,
        val phase: String,
        val reason: String? = null,
        val lastChecked: Long? = null,
        val nextAttempt: Long? = null,
        val approved: String? = null,
        val told: String? = null,
        val urgency: String? = null,
        val mandatoryReason: String? = null,
        val page: String? = null,
    )

    companion object {
        private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
        private const val CRITICAL = "critical"
        private const val MANDATORY = "mandatory"

        private fun phaseName(phase: UpdatePhase): String = phase::class.simpleName.orEmpty()

        private fun host(base: String): String = base.substringAfter("://").substringBefore('/')

        /** Whether [e] says there is no network at all, rather than that one host failed. */
        internal fun offline(e: Throwable): Boolean {
            var cause: Throwable? = e
            var depth = 0
            while (cause != null && depth < 8) {
                if (cause is UnknownHostException || cause is NoRouteToHostException) return true
                if (cause is ConnectException && cause.message.orEmpty().contains("unreachable", ignoreCase = true)) return true
                cause = cause.cause
                depth++
            }
            return false
        }
    }
}
