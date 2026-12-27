package dev.hivens.loader.forge

import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.api.loader.MojangRule
import dev.hivens.launch.api.loader.libraryRulesAllow
import dev.hivens.machine.OS
import kotlinx.serialization.Serializable

/**
 * The `install_profile.json` of an installer that carries no `version.json`, which is every one up to 14.23.4 and the
 * builds of 14.23.5 before 2851: the profile is [versionInfo] in it, and the jar of Forge lies at the root of the
 * installer. A later `install_profile.json` has neither field.
 */
@Serializable
internal data class OldInstallProfile(val install: OldInstall? = null, val versionInfo: OldVersionInfo? = null) {
    /** The libraries of the class path here. The natives among them are the vanilla base's own, which brings them. */
    fun hostLibraries(): List<OldLibrary> =
        versionInfo?.libraries.orEmpty().filter { it.natives.isEmpty() && libraryRulesAllow(it.rules, OS.platform.mojang) }
}

/** The jar of Forge: [path] is its coordinate and [filePath] the name it lies under in the installer. */
@Serializable
internal data class OldInstall(val path: String, val filePath: String)

@Serializable
internal data class OldVersionInfo(
    val mainClass: String,
    val minecraftArguments: String? = null,
    val libraries: List<OldLibrary> = emptyList(),
)

/** A library by its coordinate. [url] is the maven it is in, null for Mojang's, and the first of [checksums] is the sha1 of the jar there. */
@Serializable
internal data class OldLibrary(
    val name: String,
    val url: String? = null,
    val checksums: List<String> = emptyList(),
    val rules: List<MojangRule> = emptyList(),
    val natives: Map<String, String> = emptyMap(),
) {
    fun addressIn(maven: String): String = "${maven.trimEnd('/')}/${MavenCoord.parse(name).relativePath}"
}

/** Where a library of an old installer was found, kept so that a relaunch asks nothing. */
@Serializable
internal data class FoundLibrary(val url: String, val sha1: String?)
