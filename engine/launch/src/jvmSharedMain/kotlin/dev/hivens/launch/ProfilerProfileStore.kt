package dev.hivens.launch

import dev.hivens.files.readUtf8
import dev.hivens.jvm.AutomaticHeap
import dev.hivens.jvm.HeapDeriver
import dev.hivens.jvm.HeapProfile
import dev.hivens.jvm.ProfilerMetrics
import dev.hivens.files.AtomicFiles
import dev.hivens.machine.SystemMemory
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory
import java.nio.file.Files
import java.nio.file.Path

/**
 * Reads the profiler agent's per-session metrics and reads/writes the persisted
 * per-(machine, instance) [HeapProfile]. Both files live in the instance's own
 * working directory -- the same dir the game runs in -- so they follow that
 * instance's lifetime and never leak across machines.
 *
 * Dir-agnostic on purpose: the caller knows whether a launch is a pack instance
 * (`instances/<dir>/`) or an SC server (`clients/<assetDir>/`) and passes the
 * right directory.
 */
class ProfilerProfileStore(private val json: Json) {

    private val log = LoggerFactory.getLogger(ProfilerProfileStore::class.java)

    /** Path the agent should write this launch's session metrics to. */
    fun metricsPath(instanceDir: Path): Path = instanceDir.resolve(METRICS_FILE)

    /** The previous session's metrics the agent left behind, or null if none/unreadable. */
    fun readMetrics(instanceDir: Path): ProfilerMetrics? {
        val file = metricsPath(instanceDir)
        if (!Files.exists(file)) return null
        return try {
            json.decodeFromString<ProfilerMetrics>(readUtf8(file))
        } catch (e: Exception) {
            log.warn("Unreadable profiler metrics at {}; ignoring", file, e)
            null
        }
    }

    /** The persisted heap profile for [instanceDir], or null if none/unreadable. */
    fun readProfile(instanceDir: Path): HeapProfile? {
        val file = instanceDir.resolve(PROFILE_FILE)
        if (!Files.exists(file)) return null
        return try {
            json.decodeFromString<HeapProfile>(readUtf8(file))
        } catch (e: Exception) {
            log.warn("Unreadable heap profile at {}; starting fresh", file, e)
            null
        }
    }

    /**
     * The profile the next launch of [instanceDir] runs with: the kept one with the session since folded in, and the
     * heap derived from both. Null for that heap where there is nothing to derive it from, and the launch takes
     * [baselineMb]. Writes nothing, so whoever shows the number asks what the launch will ask.
     */
    fun nextProfile(instanceDir: Path, baselineMb: Int): HeapProfile {
        val kept = readProfile(instanceDir) ?: HeapProfile()
        // foldSample drops zero-signal records (no GC and peak 0), so a run of them can't evict good samples and
        // collapse the heap back to the static base. Reliability is filtered per term in the deriver.
        val samples = HeapDeriver.foldSample(kept.recentSamples, readMetrics(instanceDir), SAMPLE_WINDOW)
        // 1024 is the modded-client floor normalizeMemory also enforces. Before anything was derived the heap the pack
        // ran with is the baseline, and without it one light session took the heap down to its own peak.
        val derived = HeapDeriver.derive(
            samples, SystemMemory.heapBudgetMb(), floorMb = 1024, current = kept.derivedHeapMb ?: baselineMb,
        )
        return kept.copy(derivedHeapMb = derived, recentSamples = samples)
    }

    /** The heap in MB a launch of [instanceDir] takes with none set: the machine's share, and what its sessions make of it where it [followsSessions]. */
    fun automaticHeapMb(instanceDir: Path, followsSessions: Boolean): Int {
        val baseline = AutomaticHeap.compute(SystemMemory.heapBudgetMb())
        return if (followsSessions) nextProfile(instanceDir, baseline).derivedHeapMb ?: baseline else baseline
    }

    fun writeProfile(instanceDir: Path, profile: HeapProfile) {
        val file = instanceDir.resolve(PROFILE_FILE)
        try {
            AtomicFiles.writeString(file, json.encodeToString(profile))
        } catch (e: Exception) {
            log.error("Failed to persist heap profile at {}", file, e)
        }
    }

    /** Consumes the agent's metrics file so a session is folded exactly once. */
    fun deleteMetrics(instanceDir: Path) {
        val _ = runCatching { Files.deleteIfExists(metricsPath(instanceDir)) }
    }

    companion object {
        /** What the agent writes beside an instance after a session, which this reads. */
        const val METRICS_FILE = "profiler-metrics.json"

        /** The heap profile this derives from those metrics and keeps beside the same instance. */
        const val PROFILE_FILE = "profiler.json"

        /**
         * How many recent samples to keep in the rolling window. Each carries a
         * reliable live set OR a positive peak (`HeapDeriver.foldSample` admits
         * them; the deriver filters reliability per term).
         */
        const val SAMPLE_WINDOW = 5
    }
}
