package dev.hivens.launcher.instance

import dev.hivens.catalogue.api.BuildContent
import dev.hivens.catalogue.api.BuildFile
import dev.hivens.catalogue.api.ProjectBuild
import dev.hivens.launcher.content.ModUpdateChannel
import dev.hivens.pack.content.ContentKind

/*
 * Where a build of a project goes in a pack, and which build of a project a pack
 * should take.
 *
 * What a build is ([ProjectBuild.content]) is its source's to say, and it may say
 * several. A mod that also ships as a data pack is both, and in a pack that runs
 * its loader it is a mod.
 */

/** Why a build has no place in a pack. */
enum class PlacementRefusal {
    /** A mod for a loader the pack does not run, or any mod in a pack that runs none. */
    WrongLoader,

    /** A data pack. It belongs to a world, and choosing one is not offered yet. */
    Datapack,

    /** A whole modpack. It is installed as a pack of its own, not into one. */
    Modpack,

    /** A server plugin. A client has nowhere to load it from. */
    Plugin,

    /** Its source does not say what it is. */
    Unknown,
}

/** Where a build goes: a content folder, or nowhere and why. */
sealed interface Placement {
    data class Into(val kind: ContentKind) : Placement
    data class Refused(val reason: PlacementRefusal) : Placement
}

/**
 * Where this build goes in a pack that [runs] the builds made for those loaders, none for a pack
 * that runs no mods.
 *
 * A mod for one of them wins over everything else the build also is, so
 * a hybrid lands in `mods/` where the loader reads it. A shader for Iris or
 * OptiFine goes to `shaderpacks/` whether or not the pack carries either: no
 * source checks that, and the folder is where the player would put it by hand.
 * A modpack comes before all of it, since a source may list one under the loaders
 * its pack runs, and read by loaders alone a Fabric modpack is a Fabric mod.
 */
fun ProjectBuild.placementIn(runs: List<String>): Placement {
    val named = loaders.map { it.lowercase() }
    return when {
        BuildContent.Modpack in content -> Placement.Refused(PlacementRefusal.Modpack)
        runs.any { it in named } -> Placement.Into(ContentKind.Mod)
        BuildContent.ResourcePack in content -> Placement.Into(ContentKind.ResourcePack)
        BuildContent.ShaderPack in content -> Placement.Into(ContentKind.ShaderPack)
        BuildContent.Mod in content -> Placement.Refused(PlacementRefusal.WrongLoader)
        BuildContent.DataPack in content -> Placement.Refused(PlacementRefusal.Datapack)
        BuildContent.Plugin in content -> Placement.Refused(PlacementRefusal.Plugin)
        else -> Placement.Refused(PlacementRefusal.Unknown)
    }
}

/** The file of a build an install takes, with what fetches it and what proves it. */
data class InstallableFile(val filename: String, val url: String, val sha1: String, val size: Long)

/** [ProjectBuild.file] where its source says both where it is fetched and what its bytes have to be, else null. */
val ProjectBuild.installable: InstallableFile? get() = file?.installable

private val BuildFile.installable: InstallableFile?
    get() {
        return InstallableFile(filename, url ?: return null, sha1 ?: return null, size)
    }

/**
 * The build of a project a pack should take from [listing], or null when none
 * runs there.
 *
 * A build fits when it names [mcVersion] (a blank one is not a constraint) and has
 * a place in a pack that [runs] the builds of those loaders. Of those, the newest by publish date on the stablest
 * channel that has any: a project publishing releases is not handed an alpha
 * because the alpha is newer, and one that only ever published betas still gets
 * its newest beta. The listing's own order is not trusted, since no source
 * promises one.
 */
fun chooseBuild(
    listing: List<ProjectBuild>,
    mcVersion: String,
    runs: List<String>,
    channel: ModUpdateChannel = ModUpdateChannel.Release,
): ProjectBuild? {
    val fitting = listing.filter { v ->
        v.installable != null &&
            (mcVersion.isBlank() || mcVersion in v.gameVersions) &&
            v.placementIn(runs) is Placement.Into
    }
    for (channels in channel.rungs) {
        fitting.filter { v -> channels.any { it.wire.equals(v.versionType, ignoreCase = true) } }
            .maxByOrNull { it.datePublished }
            ?.let { return it }
    }
    return null
}
