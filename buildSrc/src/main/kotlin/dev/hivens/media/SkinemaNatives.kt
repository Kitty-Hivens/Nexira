package dev.hivens.media

import java.io.File
import org.gradle.api.provider.ProviderFactory

/**
 * What skinema decodes with on the machine that builds, as a dependency at [version], or null where no bundle is made for
 * it. The launcher ships it, and the tests of what plays through skinema run with it.
 */
fun skinemaNatives(providers: ProviderFactory, version: String): String? {
    val hostOs = providers.systemProperty("os.name").get().lowercase()
    val hostArch = providers.systemProperty("os.arch").get().lowercase()
    val hostArm64 = hostArch == "aarch64" || hostArch == "arm64"
    // Null where there is no bundle to ship, which from 0.10.0 is the Intel mac:
    // macos-x64 is no longer built or published, because it cross-compiled on an
    // arm mac and an arm JVM cannot load x86_64 dylibs, so it was the one bundle
    // nobody could load to check it. Such a host takes the route of any machine
    // with no bundle on the classpath, which is the system's own FFmpeg through
    // the loader's last fallback, and Homebrew on Intel installs into
    // /usr/local/lib where dyld already looks. Naming the classifier anyway
    // would fail resolution rather than fall back.
    val classifier = when {
        // Linux splits by C library as well as by architecture, so the key is the
        // one skinema's own loader computes (dev.hivens.skinema.libav
        // .nativesPlatform) rather than os.name + os.arch. Handing a musl host the
        // glibc bundle is not a load error: the loader looks for a linux-musl tree,
        // finds none, and falls through to the system libraries as though no natives
        // had been shipped at all.
        hostOs.contains("linux")   -> {
            val libc = if (hostIsMusl()) "linux-musl" else "linux"
            if (hostArm64) "decode-$libc-arm64" else "decode-$libc-x64"
        }
        hostOs.contains("windows") -> if (hostArm64) "decode-windows-arm64" else "decode-windows-x64"
        hostOs.contains("mac") || hostOs.contains("darwin") ->
            if (hostArm64) "decode-macos-arm64" else null
        else -> error("skinema-natives: no decode classifier for host OS '$hostOs' (arch '$hostArch')")
    }
    return classifier?.let { "dev.hivens:skinema-natives:$version:$it" }
}

/**
 * Whether the host links musl rather than glibc, which decides half of the
 * skinema-natives classifier above.
 *
 * The mappings of the running process, not the filesystem: a host can carry
 * both C libraries (Alpine with gcompat, a glibc JVM unpacked onto a musl
 * system), and what matters is the one the JVM that dlopens these libraries
 * actually uses. A glibc marker settles it outright, because under gcompat a
 * glibc process maps musl's loader too (gcompat's ld-linux shim is itself a
 * musl program), so a musl marker on its own would misread exactly the host
 * that motivates reading the mappings.
 *
 * Read directly rather than through providers.fileContents: /proc/self/maps
 * reports a length of zero, which is not the shape a file-contents provider is
 * built to read. The answer is a property of the machine, so a configuration
 * cache entry reused on that machine still holds. ISO-8859-1 because one
 * non-UTF-8 byte in a mapped file name would otherwise fail the decode of the
 * whole file and silently answer glibc.
 */
private fun hostIsMusl(): Boolean {
    val maps = runCatching { File("/proc/self/maps").readText(Charsets.ISO_8859_1) }.getOrNull() ?: return false
    var musl = false
    for (line in maps.lineSequence()) {
        // The path is the sixth field and runs to the end of the line: the kernel
        // pads to the column with spaces, does not escape spaces inside the path,
        // and appends " (deleted)" once the file is unlinked.
        val path = line.split(' ', limit = 6).getOrNull(5)?.trimStart()?.removeSuffix(" (deleted)")
        if (path.isNullOrEmpty() || path.startsWith('[')) continue
        val name = path.substringAfterLast('/')
        if (name.startsWith("libgcompat.") || name.startsWith("libc.so.6") || name.startsWith("ld-linux-")) return false
        if (name.startsWith("ld-musl-") || name.startsWith("libc.musl-")) musl = true
    }
    return musl
}
