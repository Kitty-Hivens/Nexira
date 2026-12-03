package dev.hivens.core.update.release

/** The platform a release index is published for, as the index names it: the system and the processor, `linux-x64`, `windows-x64`, `macos-arm64`. */
object ReleasePlatform {
    /** The platform this JVM runs on, by its system and processor properties. */
    fun current(): String = of(System.getProperty("os.name").orEmpty(), System.getProperty("os.arch").orEmpty())

    /** The platform of the system [os] and the processor [arch] as a JVM names them. */
    fun of(os: String, arch: String): String {
        val system = when {
            os.startsWith("Windows", ignoreCase = true) -> "windows"
            os.startsWith("Mac", ignoreCase = true) -> "macos"
            else -> os.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "unknown" }
        }
        val processor = when (arch.lowercase()) {
            "amd64", "x86_64" -> "x64"
            "aarch64", "arm64" -> "arm64"
            else -> arch.lowercase().filter { it.isLetterOrDigit() }.ifEmpty { "unknown" }
        }
        return "$system-$processor"
    }
}
