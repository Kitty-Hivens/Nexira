package dev.hivens.memory

import java.util.ServiceLoader

/**
 * What the managed runtime says about itself, read by whatever knows this runtime. Without a reader on the class path the
 * heap and the threads are still there, since every runtime answers those.
 */
interface ManagedReader {
    /** [withNativeCategories] asks for [ManagedReading.nativeMemory], which costs the process a few permanent megabytes. */
    fun read(withNativeCategories: Boolean): ManagedReading

    fun requestCollection()

    /** How long the process has been stopped by collections since it began. */
    fun totalPauseMs(): Long

    companion object {
        /** The reader on the class path, or the one that asks only what every runtime answers. */
        val found: ManagedReader by lazy {
            ServiceLoader.load(ManagedReader::class.java, ManagedReader::class.java.classLoader).firstOrNull() ?: AnyRuntime
        }
    }
}

/** One reading, in the units [MemoryReport] shows. Null is what this runtime does not say. */
class ManagedReading(
    val heap: MemoryReport.Region,
    val threads: Int,
    val pools: List<MemoryReport.Region> = emptyList(),
    val collectors: List<MemoryReport.Collector> = emptyList(),
    val classesLoaded: Long? = null,
    val directBufferMb: Long = 0,
    val uptimeMs: Long? = null,
    val ergonomics: List<Pair<String, String>> = emptyList(),
    /** The raw native-memory-tracking summary, when it was asked for and the runtime has one. */
    val nativeMemory: String? = null,
)

internal object AnyRuntime : ManagedReader {
    override fun read(withNativeCategories: Boolean): ManagedReading {
        val runtime = Runtime.getRuntime()
        val committed = runtime.totalMemory()
        return ManagedReading(
            heap = MemoryReport.Region("heap", (committed - runtime.freeMemory()).toMb(), committed.toMb(), runtime.maxMemory().toMb()),
            threads = Thread.getAllStackTraces().size,
        )
    }

    override fun requestCollection() = Runtime.getRuntime().gc()

    override fun totalPauseMs(): Long = 0
}

private fun Long.toMb(): Long = this / (1024 * 1024)
