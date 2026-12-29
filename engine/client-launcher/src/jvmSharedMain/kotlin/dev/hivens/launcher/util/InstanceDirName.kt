package dev.hivens.launcher.util

import java.nio.charset.Charset

/**
 * The directory name for a new instance: its name made filesystem-safe and
 * bounded, then its id whole.
 *
 * The id goes after the bound, never inside it. Every installer used to bound
 * `"$name-$id"` as one string, so a long name pushed the id out, part or all of
 * it: two packs landed in one directory, the second install copied over the
 * first, and cancelling it deleted both. The bound keeps an absolute path well
 * inside PATH_MAX for a deep data directory.
 *
 * A letter outside ASCII is kept where [encodes] has it. The game is handed the
 * directory on its command line, and a Java reads that in the system's own encoding:
 * on Windows a letter its code page has not arrives as a question mark.
 */
internal fun instanceDirName(name: String, instanceId: String, encodes: (String) -> Boolean = SYSTEM_ENCODING::encodes): String {
    val safe = name.trim().replace(UNSAFE, "_").replace(BEYOND_ASCII) { if (encodes(it.value)) it.value else "_" }
    // The bound can fall between the two halves of one character.
    return safe.take(NAME_BUDGET).trimEnd { it.isHighSurrogate() } + "-" + instanceId
}

private fun Charset.encodes(text: String): Boolean = newEncoder().canEncode(text)

/** What the system hands a command line and a path over in. Android says nothing of it and has UTF-8. */
private val SYSTEM_ENCODING: Charset =
    runCatching { Charset.forName(System.getProperty("sun.jnu.encoding")) }.getOrDefault(Charsets.UTF_8)

/** Room for the name, leaving the separator and a 36-character id within the old bound of 96. */
private const val NAME_BUDGET = 59

/** All but letters and digits of any script, and what a person writes between them that every file system takes. */
private val UNSAFE = Regex("""[^\p{L}\p{M}\p{N} ()._-]""")

private val BEYOND_ASCII = Regex("""[^\x00-\x7F]""")
