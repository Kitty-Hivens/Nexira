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
     * before spawning this pack. Null is a pack that names none,
     * which wants a licence. A record from before this field reads
     * back as null.
     */
    val authRequirement: PackAuthRequirement? = null,
    /**
     * Whether [javaMajor] is what the author of the pack named. False where the source names none and it is only what
     * the Minecraft version was read as when the pack was installed.
     */
    val javaDeclared: Boolean = false,
) {
    /** The Java the author of the pack named, or null where nobody did. */
    val declaredJava: Int? get() = javaMajor.takeIf { javaDeclared }
}
