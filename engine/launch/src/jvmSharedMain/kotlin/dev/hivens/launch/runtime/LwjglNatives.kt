package dev.hivens.launch.runtime

import dev.hivens.launch.api.loader.LibrarySpec
import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.runtime.loader.ResolvedRuntime
import java.nio.file.Path
import java.util.zip.ZipFile

/**
 * The LWJGL 3 modules of [runtime] that came with no native library for this machine, each named with [classifier].
 *
 * What a loader or Mojang brought is the answer, and only what neither did is named here: a second copy of a library
 * beside the loader's own is two of one module to the game. The release is the one of the jar on the classpath,
 * since the native half has to match it, and a variant of it, `3.4.1-unsafe`, has the natives of its release.
 *
 * Nothing is named for a release before 3.3: LWJGL publishes no arm64 for those, on any system, and [fittedToArm64] has
 * a later one in their place. Nor for Vulkan, whose module has a native half on macOS alone and opens the system's own
 * elsewhere. Asked for, it would be asked for again at every launch, and a launch with no network would fail on it.
 */
internal fun missingLwjglNatives(runtime: ResolvedRuntime, classifier: String): List<MavenCoord> {
    val brought = runtime.natives.map { it.fileName.toString() } + runtime.libraries.filter { it.coord.nativeClassifier != null }.map { it.path.fileName.toString() }
    return runtime.libraries.map { it.coord }
        .filter { it.group == "org.lwjgl" && it.nativeClassifier == null && it.artifact != "lwjgl-vulkan" }
        .mapNotNull { module ->
            val release = module.version.substringBefore('-')
            // A native is told by the name of its jar, the platform behind the version or in the name of the artifact.
            val here = brought.any { it.startsWith("${module.artifact}-$release-natives-") || it.startsWith("${module.artifact}-natives-") }
            MavenCoord(module.group, module.artifact, release, classifier).takeIf { !here && publishesArm64(release) }
        }
        .distinct()
}

internal fun publishesArm64(release: String): Boolean {
    val (major, minor) = release.split('.').map { it.toIntOrNull() ?: return false }.takeIf { it.size >= 2 } ?: return false
    return major > 3 || major == 3 && minor >= 3
}

/**
 * The LWJGL 2 natives for [classifier], where [runtime] has that LWJGL and nobody brought any: every game up to 1.12.2
 * that no loader moved onto LWJGL 3. Its authors never built one for arm64. These are HMCL's, whose launcher puts them
 * in place of Mojang's for every release of LWJGL 2 the game was made with, so they go by no version.
 *
 * Windows is left out: there is no Java 8 for it on arm64, and the 11 in its place is too new for the loaders of these games.
 */
internal fun lwjgl2NativesFor(runtime: ResolvedRuntime, classifier: String): LibrarySpec? {
    if (runtime.libraries.none { it.coord.groupArtifact == "org.lwjgl.lwjgl:lwjgl" } || runtime.hasLwjglNatives) return null
    return LWJGL2_ARM64[classifier]
}

/** Whether the game has a native LWJGL at all. Without one it dies as it opens its window. */
internal val ResolvedRuntime.hasLwjglNatives: Boolean get() = natives.any { "lwjgl" in it.fileName.toString() }

/**
 * Whether [runtime] can open its window with [jars], the natives of a host that builds its own. Minecraft names the module
 * it opens the window through, GLFW up to 26.2 and SDL from 26.3. What such a host was first built with is GLFW, so SDL is
 * looked for in the archives themselves, and a release of them that brings it needs nothing changed here.
 */
internal fun opensWindow(runtime: ResolvedRuntime, jars: List<Path>): Boolean {
    val modules = runtime.libraries.mapTo(HashSet()) { it.coord.groupArtifact }
    if ("org.lwjgl:lwjgl-sdl" !in modules || "org.lwjgl:lwjgl-glfw" in modules) return true
    return jars.any { jar -> ZipFile(jar.toFile()).use { zip -> zip.entries().asSequence().any { it.name.substringAfterLast('/') == SDL } } }
}

private const val SDL = "libSDL3.so"

/** Pinned here by their digest, since they are built by neither Mojang nor LWJGL. */
private val LWJGL2_ARM64: Map<String, LibrarySpec> = mapOf(
    "natives-linux-arm64" to lwjgl2("2.9.3-linux-arm64", "c47df34b6a0414b2d9972f602d0c85191129d69c", 7_346_768),
    "natives-macos-arm64" to lwjgl2("2.9.3-rc1-osx-arm64", "042ef2024a9a4054952c496c9ebcdb83345dabe0", 500_107),
)

private fun lwjgl2(version: String, sha1: String, size: Long): LibrarySpec {
    val coord = MavenCoord("org.glavo.hmcl", "lwjgl2-natives", version)
    return LibrarySpec(coord, url = "${RuntimeProvisioner.MAVEN_CENTRAL}/${coord.relativePath}", sha1 = sha1, size = size)
}
