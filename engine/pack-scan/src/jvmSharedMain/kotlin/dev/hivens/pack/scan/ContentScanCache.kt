package dev.hivens.pack.scan

import jetbrains.exodus.ArrayByteIterable
import jetbrains.exodus.ByteIterable
import jetbrains.exodus.bindings.StringBinding
import jetbrains.exodus.env.Environment
import jetbrains.exodus.env.Store
import jetbrains.exodus.env.StoreConfig
import jetbrains.exodus.env.Transaction
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

/**
 * Persistent cache of parsed archive metadata over Xodus, so re-opening a pack's
 * Content tab reads from the DB instead of cracking every jar again. Keyed by the
 * archive's own path, which a switch off and on does not change,
 * and validated by size + last-modified time so a real content change re-parses.
 * Plaintext (sorted) path keys let [retain] range-scan an instance's entries and drop
 * the ones whose files were deleted.
 */
class ContentScanCache(
    // Asked for at each operation, null when it could not be opened: a miss, and
    // a write dropped, rather than a failure. See XodusDiskStore.
    private val environment: () -> Environment?,
    private val storeName: String,
    private val json: Json,
) {
    constructor(env: Environment, storeName: String, json: Json) : this({ env }, storeName, json)

    private val env: Environment get() = environment() ?: throw IllegalStateException("cache database unavailable")

    private val log = LoggerFactory.getLogger(ContentScanCache::class.java)

    /**
     * Cached scan for [canonicalPath] if present, written by the current parser
     * format AND still matching [size]+[mtime], else null. The format gate makes
     * a parser fix (a truncated-name regex, a changed metadata priority) refresh
     * entries whose files never changed on disk.
     */
    fun lookup(canonicalPath: String, size: Long, mtime: Long): CachedScan? {
        val bytes = runCatching {
            env.computeInTransaction { txn -> store(txn).get(txn, key(canonicalPath))?.toByteArray() }
        }.getOrNull() ?: return null
        val scan = runCatching { json.decodeFromString(CachedScan.serializer(), bytes.decodeToString()) }.getOrNull() ?: return null
        return scan.takeIf { it.format == FORMAT && it.sizeBytes == size && it.mtimeMillis == mtime }
    }

    fun put(canonicalPath: String, size: Long, mtime: Long, meta: ArchiveMeta?) {
        runCatching {
            val bytes = encodeBounded(canonicalPath, size, mtime, meta) ?: return
            env.executeInTransaction { txn -> store(txn).put(txn, key(canonicalPath), ArrayByteIterable(bytes)) }
        }.onFailure { log.warn("scan cache write failed for {}", canonicalPath, it) }
    }

    /**
     * Encodes an entry, keeping it under [MAX_ENTRY_BYTES]. A single Xodus
     * loggable must fit the environment's log file: an oversized write throws
     * TooBigLoggableException and rolls the transaction back, so the cache would
     * never populate and every Content-tab open would re-parse and re-fail.
     * Icons are downscaled upstream, but a build without the processor (or an
     * icon that survived it) still needs this floor: retry without the icon so
     * the parsed metadata caches anyway, and only skip when even that is huge.
     */
    private fun encodeBounded(canonicalPath: String, size: Long, mtime: Long, meta: ArchiveMeta?): ByteArray? {
        var bytes = json.encodeToString(CachedScan.serializer(), CachedScan(size, mtime, meta, FORMAT)).encodeToByteArray()
        if (bytes.size > MAX_ENTRY_BYTES && meta?.icon != null) {
            val slim = meta.copy(icon = null)
            bytes = json.encodeToString(CachedScan.serializer(), CachedScan(size, mtime, slim, FORMAT)).encodeToByteArray()
        }
        if (bytes.size > MAX_ENTRY_BYTES) {
            log.warn("scan cache entry for {} is {} bytes even without an icon, not cached", canonicalPath, bytes.size)
            return null
        }
        return bytes
    }

    /**
     * Drop cached entries whose key is under [dirPrefix] but absent from [keep], the
     * files removed since the last scan. [dirPrefix] MUST end with the path separator
     * so a sibling instance dir sharing a name prefix (`.../X` vs `.../X2`) is not swept.
     */
    fun retain(dirPrefix: String, keep: Set<String>) {
        val stale = runCatching {
            env.computeInTransaction { txn ->
                val out = ArrayList<String>()
                store(txn).openCursor(txn).use { c ->
                    if (c.getSearchKeyRange(key(dirPrefix)) != null) {
                        do {
                            val k = StringBinding.entryToString(c.key)
                            if (!k.startsWith(dirPrefix)) break
                            if (k !in keep) out.add(k)
                        } while (c.next)
                    }
                }
                out
            }
        }.getOrElse { emptyList() }
        if (stale.isEmpty()) return
        runCatching {
            env.executeInTransaction { txn -> val s = store(txn); stale.forEach { s.delete(txn, key(it)) } }
        }.onFailure { log.warn("scan cache prune failed for {}", dirPrefix, it) }
    }

    private fun store(txn: Transaction): Store = env.openStore(storeName, StoreConfig.WITHOUT_DUPLICATES, txn)
    private fun key(s: String): ByteIterable = StringBinding.stringToEntry(s)
    private fun ByteIterable.toByteArray(): ByteArray = bytesUnsafe.copyOf(length)

    private companion object {
        const val MAX_ENTRY_BYTES = 1 shl 20

        // Parser-format stamp. Bump when the scanner's PARSING changes (regex
        // fixes, metadata priority) so unchanged files re-parse. Entries written
        // before the field existed default to 1 and read as misses.
        // 2: quote-aware TOML values, TOML-over-stub priority, jarVersion resolve.
        // 3: every loader the archive declares, and every game version it names.
        // 4: the ids an archive provides, nested jars included, and its requirements.
        // 5: requirements per manifest, a template [[mods]] header, nested-only jars.
        // 6: the ids every loader satisfies itself are not requirements.
        // 7: they are again, since which they are is the pack's loader's to answer.
        // 8: a nested jar provides the ids of every manifest it carries.
        const val FORMAT = 8
    }
}

/** A file's identity (size + mtime) plus its parsed [meta] (null for a shader / unparsed archive). */
@Serializable
class CachedScan(
    @SerialName("size") val sizeBytes: Long,
    @SerialName("mtime") val mtimeMillis: Long,
    val meta: ArchiveMeta? = null,
    /** Parser-format stamp. Entries from another format read as misses. */
    @SerialName("v") val format: Int = 1,
)
