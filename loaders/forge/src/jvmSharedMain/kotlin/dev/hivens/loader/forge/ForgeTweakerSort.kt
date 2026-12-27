package dev.hivens.loader.forge

import dev.hivens.launch.api.loader.LibrarySpec
import dev.hivens.launch.api.loader.MavenCoord
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * The builds of Forge whose FML sorts the list of tweakers launchwrapper is walking: those for 1.7.2, and the ones for
 * 1.6.4 and 1.7.10 from before it was mended. A list sorted in place counts as changed since Java 8, and the game ends
 * before its window opens with a ConcurrentModificationException.
 *
 * The author of Forge published the cure as a mod, LegacyJavaFixer. It is taken from Forge's maven as a library and
 * brought in by a tweaker of the launcher's own, so nothing is put into the mods of a pack.
 */
internal object ForgeTweakerSort {
    /** LegacyJavaFixer on Forge's maven. */
    const val FIXER: String = "net.minecraftforge.lex:legacyjavafixer:1.0"

    /** What has the game start with it, behind the tweaker of FML. */
    val ARGS: List<String> = listOf("--tweakClass", "dev.hivens.loader.forge.tweaker.LegacyJavaFixerTweaker")

    private const val TWEAKER_RESOURCE = "/dev/hivens/loader/forge/forge-tweaker.jar"
    private const val SORTING_TWEAKER = "cpw/mods/fml/common/launcher/FMLInjectionAndSortingTweaker.class"
    private const val SORTING_CLASS = "cpw/mods/fml/relauncher/CoreModManager.class"

    /** Whether the FML in the jar of Forge at [forge] sorts so. A mended one sorts an array, and its class names no `Collections`. */
    fun isIn(forge: InputStream): Boolean {
        var hasTweaker = false
        var sortsList = false
        ZipInputStream(forge).use { zip ->
            generateSequence { zip.nextEntry }.forEach { entry ->
                when (entry.name) {
                    SORTING_TWEAKER -> hasTweaker = true
                    SORTING_CLASS -> sortsList = "java/util/Collections" in zip.readBytes().toString(Charsets.ISO_8859_1)
                }
            }
        }
        return hasTweaker && sortsList
    }

    /** The jar of the launcher's own tweaker. */
    fun tweaker(): LibrarySpec {
        val bytes = checkNotNull(ForgeTweakerSort::class.java.getResourceAsStream(TWEAKER_RESOURCE)) { "$TWEAKER_RESOURCE is not in this build" }.use { it.readBytes() }
        val sha1 = MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }
        return LibrarySpec(MavenCoord.parse("dev.hivens:forge-tweaker:1"), sha1 = sha1, bundled = bytes)
    }
}
