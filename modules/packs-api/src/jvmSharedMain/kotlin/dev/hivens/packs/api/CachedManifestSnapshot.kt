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
     * Who the pack names the person has to be signed in as. Null is a
     * pack that names nobody, which wants a licence. A record from
     * before this field reads back as null.
     */
    val authRequirement: SignInNeed? = null,
    /**
     * Whether [javaMajor] is what the author of the pack named. False where the source names none and it is only what
     * the Minecraft version was read as when the pack was installed. Null on a record from before this field, which
     * [runsOnBy] settles.
     */
    val javaDeclared: Boolean? = null,
) {
    /** The Java the author of the pack named, or null where nobody did. */
    val declaredJava: Int? get() = javaMajor.takeIf { javaDeclared == true }
}

/**
 * [PackInstance.cachedManifest] as a launch reads it. A record from before [CachedManifestSnapshot.javaDeclared] does not hold
 * whose word its Java is, so there the source of the pack answers, found in [works]: one whose builds all name their Java
 * ([SourcePackWork.namesJava]) named this one too. A pack detached from its source keeps the word of that source.
 */
fun PackInstance.runsOnBy(works: PackWorks?): CachedManifestSnapshot? {
    val kept = cachedManifest ?: return null
    if (kept.javaDeclared != null) return kept
    val named = works?.work((forkedFrom ?: packRef).origin)?.namesJava == true
    return if (named) kept.copy(javaDeclared = true) else kept
}
