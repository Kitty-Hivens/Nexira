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
 * The catalogue loader names whose mods a pack running [packLoader] on
 * [mcVersion] loads, the pack's own first.
 *
 * Quilt loads Fabric mods. NeoForge on 1.20.1 is the fork point and still reads
 * Forge mods there, which it stopped doing from 1.20.2. Cleanroom and lwjgl3ify run
 * Forge 1.12.2 and are not catalogue loaders at all. A blank or `vanilla` loader
 * runs no mods, so it accepts none.
 */
fun acceptedLoaders(packLoader: String, mcVersion: String): List<String> =
    when (packLoader.trim().lowercase()) {
        "", "vanilla" -> emptyList()
        "quilt" -> listOf("quilt", "fabric")
        "neoforge" -> if (mcVersion.trim() == NEOFORGE_FORK_VERSION) listOf("neoforge", "forge") else listOf("neoforge")
        "cleanroom", "lwjgl3ify" -> listOf("forge")
        else -> listOf(packLoader.trim().lowercase())
    }

/**
 * Where this build goes in a pack running [packLoader] on [mcVersion].
 *
 * A mod for the pack's loader wins over everything else the build also is, so
 * a hybrid lands in `mods/` where the loader reads it. A shader for Iris or
 * OptiFine goes to `shaderpacks/` whether or not the pack carries either: no
 * source checks that, and the folder is where the player would put it by hand.
 * A modpack comes before all of it, since a source may list one under the loaders
 * its pack runs, and read by loaders alone a Fabric modpack is a Fabric mod.
 */
fun ProjectBuild.placementIn(packLoader: String, mcVersion: String): Placement {
    val named = loaders.map { it.lowercase() }
    return when {
        BuildContent.Modpack in content -> Placement.Refused(PlacementRefusal.Modpack)
        acceptedLoaders(packLoader, mcVersion).any { it in named } -> Placement.Into(ContentKind.Mod)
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
 * a place in the pack. Of those, the newest by publish date on the stablest
 * channel that has any: a project publishing releases is not handed an alpha
 * because the alpha is newer, and one that only ever published betas still gets
 * its newest beta. The listing's own order is not trusted, since no source
 * promises one.
 */
fun chooseBuild(
    listing: List<ProjectBuild>,
    mcVersion: String,
    packLoader: String,
    channel: ModUpdateChannel = ModUpdateChannel.Release,
): ProjectBuild? {
    val fitting = listing.filter { v ->
        v.installable != null &&
            (mcVersion.isBlank() || mcVersion in v.gameVersions) &&
            v.placementIn(packLoader, mcVersion) is Placement.Into
    }
    for (channels in channel.rungs) {
        fitting.filter { v -> channels.any { it.wire.equals(v.versionType, ignoreCase = true) } }
            .maxByOrNull { it.datePublished }
            ?.let { return it }
    }
    return null
}

private const val NEOFORGE_FORK_VERSION = "1.20.1"
