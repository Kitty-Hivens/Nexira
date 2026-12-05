package dev.hivens.filedialog.api

import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * What the file dialog contract may name, and the one thing it must not promise.
 *
 * The launcher is replacing a library here rather than filling a gap, and the library it replaces shaped its callers
 * around itself: its own file type, its own settings object, its own idea of what a picked file is. A contract that
 * did the same would only be a different shape of the same problem, so this one names the platform's window and
 * ordinary Java.
 */
class FileDialogsContractTest {

    private val contract = listOf(FileDialogs::class.java, FileDialog::class.java, FileFilter::class.java, Chosen::class.java)

    /** Read from the GENERIC signature: a type inside a lambda erases away, and an erased check would pass it. */
    private fun typesNamed(): List<String> = contract.flatMap { type ->
        type.declaredMethods.map { it.toGenericString() }
    }

    @Test
    fun `no provider's own library and nothing that draws reaches the contract`() {
        val foreign = listOf(
            "org.lwjgl", "sdl", "androidx.compose", "org.jetbrains.skia",
            "dev.hivens.toolkit", "dev.hivens.draw", "dev.hivens.widget",
            // The library this replaces. Its types reaching the contract would be the same captivity under a new name.
            "vinceglb", "filekit",
        )
        val wrong = typesNamed().filter { signature -> foreign.any { signature.contains(it, ignoreCase = true) } }
        assertTrue(wrong.isEmpty(), "the file dialog contract names $wrong")
    }

    /**
     * A chosen thing is readable without a path.
     *
     * The one promise that must not be made: a phone hands over a document address and a sandboxed portal can hand
     * over one too, so a contract whose only way to read a file is its path works until somebody runs it on a phone.
     */
    @Test
    fun `what is chosen can be read without having a path`() {
        val members = Chosen::class.java.declaredMethods.map { it.name }.toSet()
        assertTrue("open" in members, "a chosen file offers $members, so a path is the only way to read it")
        val path = Chosen::class.java.declaredMethods.single { it.name == "getPath" }
        assertTrue(
            path.returnType == String::class.java,
            "path answers ${path.returnType}, and it has to be allowed to answer nothing",
        )
    }

    /** All three dialogs a launcher needs. Saving is the one the library it replaces was never asked for. */
    @Test
    fun `files, a folder and somewhere to save can all be asked for`() {
        val names = FileDialogs::class.java.declaredMethods.map { it.name }.toSet()
        assertTrue(
            names.containsAll(setOf("openFiles", "openFolder", "saveFile")),
            "the contract offers $names",
        )
    }
}
