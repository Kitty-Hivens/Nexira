package dev.hivens.launch.runtime

import dev.hivens.launch.api.loader.MavenCoord
import dev.hivens.launch.runtime.loader.ResolvedRuntime

/**
 * The LWJGL 3 modules of [runtime] that came with no native library for this machine, each named with [classifier].
 *
 * What a loader or Mojang brought is the answer, and only what neither did is named here: a second copy of a library
 * beside the loader's own is two of one module to the game. The release is the one of the jar on the classpath,
 * since the native half has to match it, and a variant of it, `3.4.1-unsafe`, has the natives of its release.
 *
 * Nothing is named for a release before 3.3: LWJGL publishes no arm64 for those, on any system.
 */
internal fun missingLwjglNatives(runtime: ResolvedRuntime, classifier: String): List<MavenCoord> {
    val brought = runtime.natives.map { it.fileName.toString() } + runtime.libraries.filter { it.coord.nativeClassifier != null }.map { it.path.fileName.toString() }
    return runtime.libraries.map { it.coord }
        .filter { it.group == "org.lwjgl" && it.nativeClassifier == null }
        .mapNotNull { module ->
            val release = module.version.substringBefore('-')
            // A native is told by the name of its jar, the platform behind the version or in the name of the artifact.
            val here = brought.any { it.startsWith("${module.artifact}-$release-natives-") || it.startsWith("${module.artifact}-natives-") }
            MavenCoord(module.group, module.artifact, release, classifier).takeIf { !here && publishesArm64(release) }
        }
        .distinct()
}

private fun publishesArm64(release: String): Boolean {
    val (major, minor) = release.split('.').map { it.toIntOrNull() ?: return false }.takeIf { it.size >= 2 } ?: return false
    return major > 3 || major == 3 && minor >= 3
}
