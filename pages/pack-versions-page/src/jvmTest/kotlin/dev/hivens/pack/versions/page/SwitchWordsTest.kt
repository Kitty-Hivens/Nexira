package dev.hivens.pack.versions.page

import dev.hivens.i18n.api.Strings
import dev.hivens.pack.content.ModRoster
import dev.hivens.pack.content.PackFileEntry
import dev.hivens.pack.content.PackFileRecord
import dev.hivens.pack.ui.kit.LoaderNames
import dev.hivens.packs.api.CompatChange
import dev.hivens.packs.api.PackBuild
import dev.hivens.packs.api.UpdateCheck
import dev.hivens.packs.api.UpdateDirection
import java.nio.file.Files
import java.nio.file.Path
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the confirmation of a switch tells, and which mods it names as the player's own. */
class SwitchWordsTest {
    private val folder: Path = Files.createTempDirectory("switch-words")

    @AfterTest
    fun cleanup() {
        folder.toFile().deleteRecursively()
    }

    /** Every message as its key and its arguments. */
    private val words = object : Strings {
        override val namespace = "test"
        override val language = "en"
        override val locale: Locale = Locale.ENGLISH
        override fun text(key: String, vararg args: Any?): String = (listOf(key) + args).joinToString("|")
        override fun has(key: String): Boolean = true
    }
    private val loaders = LoaderNames(mapOf("forge" to "Forge", "fabric" to "Fabric"))

    private fun said(compat: CompatChange, to: String = "2.0", added: List<String> = emptyList()) = switchWords(
        UpdateCheck.Available("1.0", to, UpdateDirection.Unknown, compat, plan = null, targetKey = "b"),
        installed = PackBuild("1.0", id = "a", minecraftVersion = "1.20.1", loaderName = "forge"),
        target = PackBuild(to, id = "b", minecraftVersion = "1.20.1", loaderName = "fabric"),
        added = added, loaders = loaders, s = words,
    ).lines()

    @Test
    fun `the player's own mods are named where the loader changes and nowhere else`() {
        val own = listOf("a.jar", "b.jar", "c.jar", "d.jar")
        assertEquals(listOf("packVersionsConfirmBody|1.0|2.0", "packVersionsOwnMods|4|a.jar, b.jar, c.jar +1"), said(CompatChange.LoaderSwap, added = own))
        assertEquals(listOf("packVersionsConfirmBody|1.0|2.0"), said(CompatChange.McBump, added = own))
        assertEquals(listOf("packVersionsConfirmBody|1.0|2.0"), said(CompatChange.LoaderSwap))
    }

    @Test
    fun `two builds of one number are told apart by what they run on`() {
        assertEquals(listOf("packVersionsConfirmBody|1.0 (1.20.1 Forge)|1.0 (1.20.1 Fabric)"), said(CompatChange.LoaderSwap, to = "1.0"))
    }

    @Test
    fun `the player's own mods are those the pack did not place, and nobody's where nothing recorded that`() {
        fun file(path: String) = folder.resolve(path).let { Files.createDirectories(it.parent); Files.writeString(it, path) }
        listOf("mods/pack.jar", "mods/1.20.1/inner.jar", "mods/mine.jar", "mods/notes.txt", "mods/off.jar.disabled").forEach(::file)

        assertEquals(emptyList(), addedMods(folder, ModRoster()), "no record")

        PackFileRecord.write(folder, listOf("mods/pack.jar", "mods/1.20.1/inner.jar", "config/a.txt").associateWith { PackFileEntry("", 1, 0, null) })
        assertEquals(listOf("mine.jar"), addedMods(folder, ModRoster()))
    }
}
