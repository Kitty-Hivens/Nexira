package dev.hivens.jvm

import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory

private val cdsLog = LoggerFactory.getLogger("dev.hivens.jvm.CdsConfig")

/**
 * Pure-data model for the experimental JVM-args builder UI. Represents
 * user choices for tuning the game JVM -- GC algorithm, G1 / Z /
 * Shenandoah tuning, AppCDS, JIT, performance flags, JFR -- and emits
 * a list of `-XX:` / `-X` arguments via [toArgs]. Result drops into an
 * instance's own free-text jvmArgs (space-joined) so the existing launch
 * path picks it up unchanged.
 *
 * Liberica ships JFR, ZGC, Shenandoah, AppCDS, and large-page support
 * unrestricted -- the full surface is fair game; no Oracle
 * commercial-feature lockouts.
 *
 * The model is intentionally dumb: no validation, no platform-specific
 * gating. UI layer surfaces "Linux only" hints and filters presets
 * needing a JDK newer than the configured runtime.
 */
@Serializable
data class JvmConfig(
    /** Null leaves the collector to the JVM. */
    val gc: GcChoice? = null,
    val g1: G1Tuning = G1Tuning.Stock,
    val zgc: ZgcTuning = ZgcTuning.Defaults,
    val shenandoah: ShenandoahTuning = ShenandoahTuning.Defaults,
    val cds: CdsConfig = CdsConfig.Disabled,
    val jit: JitConfig = JitConfig.Defaults,
    val perf: PerfFlags = PerfFlags.None,
    val jfr: JfrConfig = JfrConfig.Disabled,
    /** Flags typed by hand, appended as they are. One that names an option the rest sets takes its place. */
    val custom: List<String> = emptyList(),
) {
    /**
     * [javaMajor] is the runtime the composed args will be handed to, where a flag's
     * availability depends on it (see [ZgcTuning.toArgs]). Null when the caller does
     * not know the target -- the SmartyCraft server path has no declared Java major.
     */
    fun toArgs(javaMajor: Int? = null): List<String> {
        val composed = composed(javaMajor)
        val typed = custom.filterNot { it in composed }
        val named = typed.mapNotNullTo(HashSet()) { optionName(it) }
        return composed.filterNot { optionName(it) in named } + typed
    }

    /** What the choices alone come to, each flag once. */
    private fun composed(javaMajor: Int?): List<String> = buildList {
        gc?.let { addAll(it.toArgs()) }
        when (gc) {
            GcChoice.G1 -> addAll(g1.toArgs())
            GcChoice.Z -> addAll(zgc.toArgs(javaMajor))
            GcChoice.Shenandoah -> addAll(shenandoah.toArgs())
            GcChoice.Parallel, GcChoice.Serial, null -> Unit
        }
        addAll(cds.toArgs())
        addAll(jit.toArgs())
        addAll(perf.toArgs())
        addAll(jfr.toArgs())
    }.distinct()

    fun toArgString(javaMajor: Int? = null): String = toArgs(javaMajor).joinToString(" ")

    companion object {
        /** Written by the builder once and an option of no Java, so it is dropped where it is read. */
        private const val NO_SUCH_OPTION = "-XX:+AutoSharedArchiveAtExit"

        /** The option an `-XX:` flag sets, however it sets it, and null for any other argument. */
        private fun optionName(arg: String): String? =
            if (arg.startsWith("-XX:")) arg.removePrefix("-XX:").trimStart('+', '-').substringBefore('=') else null

        private const val UNLOCK_EXPERIMENTAL = "-XX:+UnlockExperimentalVMOptions"

        /**
         * The configuration a pack's stored arguments come to, for the builder to start from.
         *
         * What it composes again is those arguments, with no more beside them than a collector cannot do without: an
         * option they do not set stays unset, and a token no field stands for, or one a field cannot hold as it is
         * written, is kept in [custom]. Of an option set twice the last one is taken, as the JVM does.
         */
        fun fromArgs(raw: String): JvmConfig {
            val toks = raw.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
            if (toks.isEmpty()) return JvmConfig()

            fun has(f: String) = f in toks
            fun value(prefix: String): String? = toks.lastOrNull { it.startsWith(prefix) }?.substring(prefix.length)
            fun intv(prefix: String): Int? = value(prefix)?.toIntOrNull()
            fun mb(prefix: String): Int? = value(prefix)?.removeSuffix("M")?.toIntOrNull()

            val gc = when {
                has("-XX:+UseParallelGC") -> GcChoice.Parallel
                has("-XX:+UseZGC") -> GcChoice.Z
                has("-XX:+UseShenandoahGC") -> GcChoice.Shenandoah
                has("-XX:+UseSerialGC") -> GcChoice.Serial
                has("-XX:+UseG1GC") -> GcChoice.G1
                else -> null
            }
            val unlock = has(UNLOCK_EXPERIMENTAL)
            val g1 = G1Tuning(
                maxPauseMs = intv("-XX:MaxGCPauseMillis="),
                regionSizeMb = mb("-XX:G1HeapRegionSize="),
                newSizePercent = intv("-XX:G1NewSizePercent="),
                maxNewSizePercent = intv("-XX:G1MaxNewSizePercent="),
                reservePercent = intv("-XX:G1ReservePercent="),
                heapWastePercent = intv("-XX:G1HeapWastePercent="),
                mixedGCCountTarget = intv("-XX:G1MixedGCCountTarget="),
                initiatingHeapOccupancyPercent = intv("-XX:InitiatingHeapOccupancyPercent="),
                mixedGCLiveThresholdPercent = intv("-XX:G1MixedGCLiveThresholdPercent="),
                rsetUpdatingPauseTimePercent = intv("-XX:G1RSetUpdatingPauseTimePercent="),
                survivorRatio = intv("-XX:SurvivorRatio="),
                maxTenuringThreshold = intv("-XX:MaxTenuringThreshold="),
                unlockExperimentalVMOptions = gc == GcChoice.G1 && unlock,
                parallelRefProcEnabled = has("-XX:+ParallelRefProcEnabled"),
                perfDisableSharedMem = has("-XX:+PerfDisableSharedMem"),
            )
            val zgc = ZgcTuning(
                unlockExperimentalVMOptions = gc == GcChoice.Z && unlock,
                generational = has("-XX:+ZGenerational"),
            )
            val shenandoah = ShenandoahTuning(
                unlockExperimentalVMOptions = gc == GcChoice.Shenandoah && unlock,
                mode = value("-XX:ShenandoahGCHeuristics=")
                    ?.let { h -> ShenandoahTuning.Heuristic.entries.firstOrNull { it.name.equals(h, ignoreCase = true) } }
                    ?: ShenandoahTuning.Heuristic.Adaptive,
            )
            val cds = when {
                value("-XX:SharedArchiveFile=") != null -> CdsConfig(CdsConfig.Mode.UseArchive, value("-XX:SharedArchiveFile="))
                value("-XX:ArchiveClassesAtExit=") != null -> CdsConfig(CdsConfig.Mode.ArchiveAtExit, value("-XX:ArchiveClassesAtExit="))
                else -> CdsConfig.Disabled
            }
            val jit = JitConfig(
                tieredCompilation = !has("-XX:-TieredCompilation"),
                codeCacheMb = mb("-XX:ReservedCodeCacheSize="),
                initialCodeCacheMb = mb("-XX:InitialCodeCacheSize="),
                compileThreshold = value("-XX:CompileThreshold=")?.toIntOrNull(),
            )
            val perf = PerfFlags(
                alwaysPreTouch = has("-XX:+AlwaysPreTouch"),
                disableExplicitGc = has("-XX:+DisableExplicitGC"),
                useLargePages = has("-XX:+UseLargePages"),
                useTransparentHugePages = has("-XX:+UseTransparentHugePages"),
                numa = has("-XX:+UseNUMA"),
                heapDumpOnOom = has("-XX:+HeapDumpOnOutOfMemoryError"),
                exitOnOom = has("-XX:+ExitOnOutOfMemoryError"),
            )
            val jfr = value("-XX:StartFlightRecording=")?.let { spec ->
                val parts = spec.split(",")
                    .mapNotNull { p -> p.split("=", limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }
                    .toMap()
                JfrConfig(
                    enabled = true,
                    durationMinutes = parts["duration"]?.removeSuffix("m")?.toIntOrNull() ?: 60,
                    settings = parts["settings"]
                        ?.let { s -> JfrConfig.SettingsPreset.entries.firstOrNull { it.name.equals(s, ignoreCase = true) } }
                        ?: JfrConfig.SettingsPreset.Default,
                    outputPath = parts["filename"],
                )
            } ?: JfrConfig.Disabled

            val config = JvmConfig(gc, g1, zgc, shenandoah, cds, jit, perf, jfr)
            // Java 21 has every option composed here, so none is missed for the Java it would be left out for.
            val composed = config.composed(javaMajor = 21)
            val held = composed.mapNotNullTo(HashSet()) { optionName(it) }
            val last = toks.associateBy { optionName(it) }
            val custom = toks.filter { it != NO_SUCH_OPTION && it !in composed && (optionName(it) !in held || last[optionName(it)] == it) }
            return config.copy(custom = custom)
        }
    }
}

// ─── GC algorithm choice ─────────────────────────────────────────────────

@Serializable
enum class GcChoice {
    /** G1GC -- recommended default for modded MC at 4-32 GB heaps. */
    G1,

    /** ParallelGC -- high throughput, latency-tolerant; old default. */
    Parallel,

    /**
     * ZGC -- sub-millisecond pauses, scales to TB heap. Stable since
     * Java 15; generational variant since Java 21 (`-XX:+ZGenerational`).
     */
    Z,

    /**
     * Shenandoah -- low-pause concurrent collector from Red Hat /
     * OpenJDK. Liberica ships it; Oracle JDK does not.
     */
    Shenandoah,

    /** SerialGC -- single-threaded, only useful for tiny heaps (< 1 GB). */
    Serial;

    fun toArgs(): List<String> = when (this) {
        G1 -> listOf("-XX:+UseG1GC")
        Parallel -> listOf("-XX:+UseParallelGC")
        Z -> listOf("-XX:+UnlockExperimentalVMOptions", "-XX:+UseZGC")
        Shenandoah -> listOf("-XX:+UnlockExperimentalVMOptions", "-XX:+UseShenandoahGC")
        Serial -> listOf("-XX:+UseSerialGC")
    }
}

// ─── G1GC tuning ─────────────────────────────────────────────────────────

/**
 * G1GC tuning knobs, null for one the JVM sets itself. Defaults match Aikar's flags -- the canonical
 * Paper / Forge server tuning that has also been the de-facto modded
 * MC client recipe for years.
 *
 * Reference: https://docs.papermc.io/paper/aikars-flags
 */
@Serializable
data class G1Tuning(
    val maxPauseMs: Int? = 200,
    val regionSizeMb: Int? = 8,
    val newSizePercent: Int? = 30,
    val maxNewSizePercent: Int? = 40,
    val reservePercent: Int? = 20,
    val heapWastePercent: Int? = 5,
    val mixedGCCountTarget: Int? = 4,
    val initiatingHeapOccupancyPercent: Int? = 15,
    val mixedGCLiveThresholdPercent: Int? = 90,
    val rsetUpdatingPauseTimePercent: Int? = 5,
    val survivorRatio: Int? = 32,
    val maxTenuringThreshold: Int? = 1,
    val unlockExperimentalVMOptions: Boolean = true,
    val parallelRefProcEnabled: Boolean = true,
    val perfDisableSharedMem: Boolean = true,
) {
    fun toArgs(): List<String> = buildList {
        if (unlockExperimentalVMOptions) add("-XX:+UnlockExperimentalVMOptions")
        if (parallelRefProcEnabled) add("-XX:+ParallelRefProcEnabled")
        maxPauseMs?.let { add("-XX:MaxGCPauseMillis=$it") }
        regionSizeMb?.let { add("-XX:G1HeapRegionSize=${it}M") }
        // G1NewSizePercent, G1MaxNewSizePercent and G1MixedGCLiveThresholdPercent
        // are experimental options (measured on JDK 25 and 26; the rest of this
        // set is not). Emitting one without the unlock above does not degrade --
        // the JVM refuses to start at all, and the launcher can only report exit
        // code 1. Skipping them leaves the JVM's own defaults for three knobs
        // while every other flag here still applies.
        if (unlockExperimentalVMOptions) {
            newSizePercent?.let { add("-XX:G1NewSizePercent=$it") }
            maxNewSizePercent?.let { add("-XX:G1MaxNewSizePercent=$it") }
        }
        reservePercent?.let { add("-XX:G1ReservePercent=$it") }
        heapWastePercent?.let { add("-XX:G1HeapWastePercent=$it") }
        mixedGCCountTarget?.let { add("-XX:G1MixedGCCountTarget=$it") }
        initiatingHeapOccupancyPercent?.let { add("-XX:InitiatingHeapOccupancyPercent=$it") }
        if (unlockExperimentalVMOptions) {
            mixedGCLiveThresholdPercent?.let { add("-XX:G1MixedGCLiveThresholdPercent=$it") }
        }
        rsetUpdatingPauseTimePercent?.let { add("-XX:G1RSetUpdatingPauseTimePercent=$it") }
        survivorRatio?.let { add("-XX:SurvivorRatio=$it") }
        maxTenuringThreshold?.let { add("-XX:MaxTenuringThreshold=$it") }
        if (perfDisableSharedMem) add("-XX:+PerfDisableSharedMem")
    }

    companion object {
        /** Aikar's flags -- the canonical modded-MC G1 recipe. */
        val AikarDefaults = G1Tuning()

        /** G1 as the JVM has it, with nothing set. */
        val Stock = G1Tuning(
            maxPauseMs = null,
            regionSizeMb = null,
            newSizePercent = null,
            maxNewSizePercent = null,
            reservePercent = null,
            heapWastePercent = null,
            mixedGCCountTarget = null,
            initiatingHeapOccupancyPercent = null,
            mixedGCLiveThresholdPercent = null,
            rsetUpdatingPauseTimePercent = null,
            survivorRatio = null,
            maxTenuringThreshold = null,
            unlockExperimentalVMOptions = false,
            parallelRefProcEnabled = false,
            perfDisableSharedMem = false,
        )
    }
}

// ─── ZGC tuning ──────────────────────────────────────────────────────────

@Serializable
data class ZgcTuning(
    val unlockExperimentalVMOptions: Boolean = true,
    /**
     * Generational ZGC, available since Java 21. Splits heap into
     * young / old like G1, dramatically improving throughput over
     * single-generation ZGC. Should always be on for Java 21+.
     */
    val generational: Boolean = true,
) {
    /**
     * [javaMajor] is the runtime these args are composed for, and `-XX:+ZGenerational`
     * is written where [JavaFlags] has it. A null major is a target nobody knows, so
     * the flag is left out there as well.
     */
    fun toArgs(javaMajor: Int? = null): List<String> = buildList {
        if (unlockExperimentalVMOptions) add("-XX:+UnlockExperimentalVMOptions")
        if (generational && javaMajor != null && JavaFlags.has("ZGenerational", javaMajor)) {
            add("-XX:+ZGenerational")
        }
    }

    companion object {
        val Defaults = ZgcTuning()
    }
}

// ─── Shenandoah tuning ──────────────────────────────────────────────────

@Serializable
data class ShenandoahTuning(
    val unlockExperimentalVMOptions: Boolean = true,
    val mode: Heuristic = Heuristic.Adaptive,
) {
    enum class Heuristic { Adaptive, Static, Compact, Aggressive }

    fun toArgs(): List<String> = buildList {
        if (unlockExperimentalVMOptions) add("-XX:+UnlockExperimentalVMOptions")
        if (mode != Heuristic.Adaptive) {
            add("-XX:ShenandoahGCHeuristics=${mode.name.lowercase()}")
        }
    }

    companion object {
        val Defaults = ShenandoahTuning()
    }
}

// ─── Class Data Sharing (AppCDS) ────────────────────────────────────────

/**
 * AppCDS speeds up cold-start by sharing the system + application
 * class archive across launches. For a 200+ mod modpack this saves
 * 1-3 seconds on every launch after the first.
 */
@Serializable
data class CdsConfig(
    val mode: Mode = Mode.Disabled,
    val archivePath: String? = null,
) {
    enum class Mode {
        Disabled,
        /** Explicit: write archive to [archivePath] at exit. */
        ArchiveAtExit,
        /** Explicit: read archive from [archivePath] (requires prior dump). */
        UseArchive,
    }

    fun toArgs(): List<String> = when (mode) {
        Mode.Disabled -> emptyList()
        // archivePath-less paths silently produce no flag; warn so a
        // misconfigured preset doesn't pretend CDS is on. UI dialog is
        // the proper validation seam; a runtime safety net is cheap.
        Mode.ArchiveAtExit -> archivePath?.let { listOf("-XX:ArchiveClassesAtExit=$it") }
            ?: emptyList<String>().also { cdsLog.warn("CDS mode=ArchiveAtExit without archivePath -- producing no -XX flag") }
        Mode.UseArchive -> archivePath?.let { listOf("-XX:SharedArchiveFile=$it") }
            ?: emptyList<String>().also { cdsLog.warn("CDS mode=UseArchive without archivePath -- producing no -XX flag") }
    }

    companion object {
        val Disabled = CdsConfig()
    }
}

// ─── JIT tuning ──────────────────────────────────────────────────────────

@Serializable
data class JitConfig(
    val tieredCompilation: Boolean = true,
    /** Reserved JIT code cache (MB). Null = JVM default (240 MB). */
    val codeCacheMb: Int? = null,
    /** Initial code cache (MB). Null = JVM default. */
    val initialCodeCacheMb: Int? = null,
    /** Method invocations before tier-4 compile. Null = default (10000). */
    val compileThreshold: Int? = null,
) {
    fun toArgs(): List<String> = buildList {
        if (!tieredCompilation) add("-XX:-TieredCompilation")
        codeCacheMb?.let { add("-XX:ReservedCodeCacheSize=${it}M") }
        initialCodeCacheMb?.let { add("-XX:InitialCodeCacheSize=${it}M") }
        compileThreshold?.let { add("-XX:CompileThreshold=$it") }
    }

    companion object {
        val Defaults = JitConfig()
    }
}

// ─── Performance / OS-level flags ───────────────────────────────────────

@Serializable
data class PerfFlags(
    /** Touch every heap page at startup. Slightly slower start, more consistent runtime. */
    val alwaysPreTouch: Boolean = true,
    /**
     * Make `System.gc()` calls a no-op. Some legacy mods call this
     * every few seconds; suppressing the explicit GC is almost always
     * a win.
     */
    val disableExplicitGc: Boolean = true,
    /**
     * `-XX:+UseLargePages`. Linux only -- requires
     * `/proc/sys/vm/nr_hugepages` pre-allocated. ~2-5% on modded MC if
     * you set it up.
     */
    val useLargePages: Boolean = false,
    /**
     * `-XX:+UseTransparentHugePages`. Linux only -- uses the kernel's
     * THP feature instead of explicit hugepages. Easier setup than
     * [useLargePages] but adds latency spikes during defrag.
     */
    val useTransparentHugePages: Boolean = false,
    /** NUMA-aware allocation. Only useful on multi-socket systems. */
    val numa: Boolean = false,
    /** Heap dump on OOM into the working directory. Crucial for diagnostics. */
    val heapDumpOnOom: Boolean = true,
    /** Exit JVM on OutOfMemoryError instead of trying to limp along. */
    val exitOnOom: Boolean = true,
) {
    fun toArgs(): List<String> = buildList {
        if (alwaysPreTouch) add("-XX:+AlwaysPreTouch")
        if (disableExplicitGc) add("-XX:+DisableExplicitGC")
        if (useLargePages) add("-XX:+UseLargePages")
        if (useTransparentHugePages) {
            add("-XX:+UnlockDiagnosticVMOptions")
            add("-XX:+UseTransparentHugePages")
        }
        if (numa) add("-XX:+UseNUMA")
        if (heapDumpOnOom) add("-XX:+HeapDumpOnOutOfMemoryError")
        if (exitOnOom) add("-XX:+ExitOnOutOfMemoryError")
    }

    companion object {
        val AikarDefaults = PerfFlags()
        val None = PerfFlags(alwaysPreTouch = false, disableExplicitGc = false, heapDumpOnOom = false, exitOnOom = false)
    }
}

// ─── JFR profiling ──────────────────────────────────────────────────────

/**
 * Java Flight Recorder -- open in OpenJDK / Liberica (Oracle-commercial
 * in older JDKs only). Drop the resulting `.jfr` into JDK Mission
 * Control or IntelliJ to inspect allocation hot spots, lock contention,
 * thread states.
 */
@Serializable
data class JfrConfig(
    val enabled: Boolean = false,
    val outputPath: String? = null,
    val durationMinutes: Int = 60,
    val settings: SettingsPreset = SettingsPreset.Default,
) {
    enum class SettingsPreset {
        /** Low-overhead default -- < 1% impact, fine for normal play. */
        Default,
        /** Higher-detail profile -- ~5% impact, captures method-level info. */
        Profile,
    }

    fun toArgs(): List<String> = buildList {
        if (!enabled) return@buildList
        val parts = mutableListOf(
            "duration=${durationMinutes}m",
            "settings=${settings.name.lowercase()}",
        )
        outputPath?.let { parts += "filename=$it" }
        add("-XX:StartFlightRecording=${parts.joinToString(",")}")
    }

    companion object {
        val Disabled = JfrConfig()
    }
}
