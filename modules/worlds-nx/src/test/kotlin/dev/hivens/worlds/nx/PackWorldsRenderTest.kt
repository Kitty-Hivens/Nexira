package dev.hivens.worlds.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxThemed
import dev.hivens.worlds.api.GameMode
import dev.hivens.worlds.api.PackWorlds
import dev.hivens.worlds.api.Server
import dev.hivens.worlds.api.ServerStatus
import dev.hivens.worlds.api.Shelf
import dev.hivens.worlds.api.World
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.EncodedImageFormat
import org.junit.jupiter.api.Tag
import java.io.File
import kotlin.test.Test
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The states of the worlds of a pack in both schemes, each written to `build/render` to be looked at. */
@Tag("integration")
class PackWorldsRenderTest {

    private fun render(name: String, dark: Boolean, pack: PackWorlds, width: Int = 1500, statuses: Map<String, ServerStatus> = emptyMap()): Bitmap {
        val scene = TestScene(width = width, height = 460, density = Density(1f)) {
            NxThemed(Themes.default, dark = dark) {
                CompositionLocalProvider(LocalTranslator provides translator("ru")) {
                    Box(Modifier.fillMaxSize().background(NxColor.page)) { PackWorldsView(pack, statuses) {} }
                }
            }
        }
        val image = scene.render()
        scene.close()
        File("build/render").apply { mkdirs() }.resolve("worlds-$name-${if (dark) "dark" else "light"}.png").writeBytes(checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
        return Bitmap.makeFromImage(image)
    }

    /** How many colours the band of the first row holds right of [from], which is one where nothing is drawn. */
    private fun Bitmap.colours(from: Int): Int = buildSet { for (y in 60 until 140) for (x in from until width) add(getColor(x, y)) }.size

    private val worlds = Shelf.Read(listOf(World("a", "Base", 1_786_586_971_000L, GameMode.Survival, "1.21.1"), World("b", "Damaged", readable = false)))

    @Test
    fun `a shelf with nothing to show holds the place of its tiles, in both schemes`() {
        for (dark in listOf(true, false)) {
            val states = listOf(
                "unread" to PackWorlds(),
                "empty" to PackWorlds(Shelf.Read(emptyList()), Shelf.Read(emptyList())),
                "unreadable" to PackWorlds(Shelf.Unreadable, Shelf.Unreadable),
            )
            states.forEach { (name, pack) -> assertTrue(render(name, dark, pack).colours(from = 1200) > 3, "$name leaves the end of its row bare") }
            render("read", dark, PackWorlds(worlds, Shelf.Read(listOf(Server("Mine", "play.example.org"), Server("10.0.0.1", "10.0.0.1", direct = true)))))
        }
    }

    @Test
    fun `a server says how many play on it, that it is asked, or that it is silent`() {
        val servers = Shelf.Read(listOf(Server("Hypixel", "mc.hypixel.net"), Server("Friends", "10.0.0.7:25570"), Server("A server with quite a long name of its own", "play.example.org"), Server("Down", "down.example.org"), Server("Asked", "asked.example.org")))
        val statuses = mapOf(
            "mc.hypixel.net" to ServerStatus.Online(26_106, 200_000, emptyList(), 87),
            "10.0.0.7:25570" to ServerStatus.Online(4, 4, listOf("Steve", "Alex", "Zuri", "Efe"), 3),
            "play.example.org" to ServerStatus.Online(131, 500, listOf("Ari", "Kai", "Noor"), 41),
            "down.example.org" to ServerStatus.Silent,
            "asked.example.org" to ServerStatus.Asking,
        )
        for (dark in listOf(true, false)) render("statuses", dark, PackWorlds(worlds, servers), statuses = statuses)
        render("statuses-narrow", true, PackWorlds(Shelf.Read(emptyList()), servers), width = 380, statuses = statuses)
    }

    @Test
    fun `one column still says what happened`() {
        val failed = render("narrow-unreadable", true, PackWorlds(Shelf.Unreadable, Shelf.Unread), width = 380)
        val waiting = render("narrow-unread", true, PackWorlds(), width = 380)
        assertNotEquals(waiting.colours(from = 0), failed.colours(from = 0))
    }
}
