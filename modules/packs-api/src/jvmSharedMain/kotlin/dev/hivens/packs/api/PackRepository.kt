package dev.hivens.packs.api

import kotlinx.coroutines.flow.StateFlow
import java.util.ServiceLoader

/**
 * Where the records of installed packs are kept: read, watch, replace and remove them by [PackInstance.id].
 *
 * The record's identity is its id, never its name, which the person can change. A store holds a record to
 * [PackIdentity] before it keeps it and refuses one that names no pack. Safe from several coroutines at once: writes are
 * serialised, so an install and a delete cannot leave the store half changed.
 */
interface PackRepository {
    /**
     * Every record, always holding a value, emitted again on every change. A [StateFlow] so a reader has the list on its
     * first frame rather than an initial value painted until a collector starts.
     */
    fun observe(): StateFlow<List<PackInstance>>

    /** The records as they are now. */
    suspend fun list(): List<PackInstance>

    /** The record with [id], or null where none is kept. */
    suspend fun get(id: String): PackInstance?

    /**
     * Keeps [instance], replacing the record with the same id.
     *
     * @throws IllegalArgumentException where its identity is malformed, see [PackIdentity.require].
     */
    suspend fun put(instance: PackInstance)

    /**
     * Rewrites the record with [id] as [transform] returns it from the record as it is at the moment of the write, and
     * answers what was written, or null where no such record is kept or the write did not happen.
     *
     * For a writer that changes some fields and must not carry the rest back from an older read: a [get] then a [put]
     * loses whatever another writer stored between the two. This default does exactly that, so a store shared by
     * concurrent writers overrides it to hold one lock across both. [transform] may run more than once and must keep
     * the id.
     */
    suspend fun update(id: String, transform: (PackInstance) -> PackInstance): PackInstance? {
        val current = get(id) ?: return null
        val next = transform(current)
        require(next.id == id) { "update of $id returned ${next.id}" }
        put(next)
        return next
    }

    /** Removes the record with [id]. Nothing happens where none is kept. */
    suspend fun delete(id: String)

    companion object {
        /** The store on the class path. Throws where the assembly brings none, since installed packs cannot be kept then. */
        val found: PackRepository by lazy {
            ServiceLoader.load(PackRepository::class.java, PackRepository::class.java.classLoader).firstOrNull()
                ?: error("Nothing keeps the records of installed packs on the class path: the assembly brought no pack store")
        }
    }
}
