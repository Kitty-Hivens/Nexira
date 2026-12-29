package dev.hivens.packs.api

import java.nio.file.Path
import kotlinx.serialization.Serializable

/**
 * What a source does to the packs it lists: installs one of its builds as a new pack, moves a pack between its builds,
 * puts a detached pack back on one of them, repairs a pack against the build it is on, says what a build contains, and
 * names the pack's cover.
 *
 * Every part is optional. One left null is one the source cannot do: nothing is offered for it, and it is refused when
 * asked. A source module brings it on what its pack source opens (`PackSourceContribution.open` in the catalogue API),
 * which then answers for the source as both its listing and this, a jar's source as one compiled in.
 */
interface SourcePackWork {
    val installer: SourceInstaller? get() = null

    val updater: PackUpdater? get() = null

    val reattacher: PackReattacher? get() = null

    val repairer: PackRepairer? get() = null

    /** What a build of the source's packs contains, without installing it. Null where the source says no more than which builds there are. */
    val contents: BuildReader? get() = null

    /** Whether `mods/` of the source's packs is held to the build, so that a mod a person put there is not kept. */
    val keepsModsToTheBuild: Boolean get() = false

    /** Whether every build of the source names the Java it was made for, see [CachedManifestSnapshot.javaDeclared]. */
    val namesJava: Boolean get() = false

    /**
     * The cover the source publishes for its pack [packId]. Null where it publishes none.
     * Asked over the network where the source has to, and a failure is thrown.
     */
    suspend fun art(packId: String): PackArt? = null
}

/**
 * What each source does to its packs, by the id a pack's record carries. The packs module answers it as a service, asked at
 * every question, so a source brought in, taken away or loaded again is what the next one reads.
 */
fun interface PackWorks {
    /** The work of the loaded source of [origin], or null where no module brings it or the pack has none. */
    fun work(origin: PackOrigin): SourcePackWork?
}

/** What [SourcePackWork] holds of the four operations. */
val SourcePackWork.operations: Set<SourceOperation>
    get() = buildSet {
        if (installer != null) add(SourceOperation.Install)
        if (updater != null) add(SourceOperation.Update)
        if (reattacher != null) add(SourceOperation.Reattach)
        if (repairer != null) add(SourceOperation.Repair)
    }

/** An operation a source does to a pack, which it can do only where its work holds it. */
enum class SourceOperation {
    Install,
    Update,
    Reattach,
    Repair,
}

/** One build of a source's pack to install, as the source lists both. */
data class SourceBuild(
    val origin: PackOrigin,
    /** The pack's id at its source. */
    val packId: String,
    val title: String,
    /** The build's own id at the source, which tells apart two builds with one label. */
    val key: String,
    /** The build's label, as a player reads it. */
    val version: String,
    val iconUrl: String? = null,
    val bannerUrl: String? = null,
    /** The build as one file, where the source serves it as one. */
    val download: BuildDownload? = null,
)

/** A build's archive, with the digest and the size its source publishes for it, null where it publishes none. */
data class BuildDownload(val url: String, val sha1: String? = null, val size: Long? = null)

/** Installs one build of a source's pack as a new pack, see [SourcePackWork.installer]. */
fun interface SourceInstaller {
    /**
     * Installs [build] as a new pack and registers it. [onReserveDir] is told the pack's folder before anything is
     * written to it, so a cancelled install can remove exactly what it left. Failures are thrown, and nothing is
     * registered then.
     */
    suspend fun install(
        build: SourceBuild,
        onReserveDir: (Path) -> Unit,
        progress: (current: Int, total: Int, filename: String) -> Unit,
    ): PackInstance
}

/** Repairs a pack against the build it is on, see [SourcePackWork.repairer]. */
fun interface PackRepairer {
    /** Measures [instance] against its build and puts right whatever does not match. */
    suspend fun repair(instance: PackInstance, progress: ((current: Int, total: Int, path: String) -> Unit)?): PackRepair

    /**
     * Puts right what a launch needs and nobody asked for: the mods, and files that are missing. A file outside `mods/` that
     * differs is left as it is, since it may be the player's edit. The whole [repair], where a source has nothing finer.
     */
    suspend fun repairForLaunch(instance: PackInstance, progress: ((current: Int, total: Int, path: String) -> Unit)?): PackRepair =
        repair(instance, progress)
}

/** What a repair looked at, how many files it put right, and the paths of the ones it could not. */
data class PackRepair(val checked: Int, val repaired: Int, val failed: List<String> = emptyList())

/** A pack's square icon and wide banner, as addresses. */
@Serializable
data class PackArt(val iconUrl: String?, val bannerUrl: String?) {
    companion object {
        val NONE = PackArt(null, null)
    }
}
