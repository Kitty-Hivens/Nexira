package dev.hivens.packs.api

import kotlinx.serialization.Serializable

/**
 * What a launch needs of the manifest a pack's source publishes: the Minecraft version, the loader and the
 * Java the build wants. Kept on [PackInstance.cachedManifest] when the pack is installed or synced, so
 * pressing play asks the source nothing and the record on disk already holds every value a command is built
 * from.
 *
 * The source's live manifest is what it is taken from, and the next sync refreshes it where the build moved.
 * A launch with no network uses whatever the last sync recorded, which is the point of keeping it.
 */
@Serializable
data class CachedManifestSnapshot(
    val minecraftVersion: String,
    val loaderName: String,
    val loaderVersion: String,
    val javaMajor: Int,
    /**
     * Which auth provider the launcher must have a live session for
     * before spawning this pack. Null = no precondition (vanilla,
     * future offline-only packs); existing serialized instances
     * predate this field and read back as null cleanly.
     */
    val authRequirement: PackAuthRequirement? = null,
)
