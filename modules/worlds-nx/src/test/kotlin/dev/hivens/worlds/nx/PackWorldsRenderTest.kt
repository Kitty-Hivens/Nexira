package dev.hivens.worlds.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.Density
import dev.hivens.i18n.api.LocalTranslator
import dev.hivens.packs.api.LaunchTarget
import dev.hivens.packs.api.LaunchTargets
import dev.hivens.themes.Themes
import dev.hivens.toolkit.compose.TestScene
import dev.hivens.ui.nx.FloatingRoom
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
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The states of the worlds of a pack in both schemes, each written to `build/render` to be looked at. */
@Tag("integration")
class PackWorldsRenderTest {

    private fun scene(dark: Boolean, pack: PackWorlds, width: Int = 1500, statuses: Map<String, ServerStatus> = emptyMap(), play: PackPlay? = null) =
        TestScene(width = width, height = 460, density = Density(1f)) {
            NxThemed(Themes.default, dark = dark) {
                CompositionLocalProvider(LocalTranslator provides translator("ru")) {
                    Box(Modifier.fillMaxSize().background(NxColor.page)) { PackWorldsView(pack, statuses, play = play) {} }
                }
            }
        }

    private fun render(
        name: String,
        dark: Boolean,
        pack: PackWorlds,
        width: Int = 1500,
        statuses: Map<String, ServerStatus> = emptyMap(),
        play: PackPlay? = null,
        over: Offset? = null,
    ): Bitmap = scene(dark, pack, width, statuses, play).use { scene ->
        over?.let { scene.sendPointerEvent(PointerEventType.Move, it) }
        repeat(20) { scene.render(it * FRAME).close() }
        val image = scene.render(20 * FRAME)
        File("build/render").apply { mkdirs() }.resolve("worlds-$name-${if (dark) "dark" else "light"}.png").writeBytes(checkNotNull(image.encodeToData(EncodedImageFormat.PNG)).bytes)
        Bitmap.makeFromImage(image)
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

    private val servers = Shelf.Read(listOf(Server("Mine", "play.example.org"), Server("10.0.0.1", "10.0.0.1", direct = true)))

    private fun SemanticsNode.all(): List<SemanticsNode> = listOf(this) + children.flatMap { it.all() }

    /** The middle of each tile that takes a press, with the label it is read by. */
    private fun TestScene.pressed(): List<Pair<String?, Offset>> = semantics { owners ->
        owners.flatMap { it.rootSemanticsNode.all() }
            .filter { SemanticsProperties.Disabled !in it.config }
            .mapNotNull { node -> node.config.getOrNull(SemanticsActions.OnClick)?.let { it.label to node.boundsInRoot.center } }
    }

    @Test
    fun `a press on a tile starts into its place, and a tile that starts nothing takes none`() {
        val asked = mutableListOf<LaunchTarget>()
        fun pressAll(into: LaunchTargets, press: Press) = scene(true, PackWorlds(worlds, servers), play = PackPlay(into, press, asked::add)).use { scene ->
            repeat(3) { scene.render(it * FRAME).close() }
            val tiles = scene.pressed()
            assertTrue(tiles.all { it.first == words("ru").text("worldsPlay") }, "$tiles")
            tiles.forEach { scene.click(it.second) }
        }

        pressAll(LaunchTargets(server = true, world = true), Press.Starts)
        val mine = LaunchTarget.Server("play.example.org")
        assertEquals(listOf(LaunchTarget.World("a"), mine, LaunchTarget.Server("10.0.0.1")), asked, "a damaged world is not started into")
        asked.clear()
        pressAll(LaunchTargets(server = true), Press.Starts)
        assertEquals(listOf<LaunchTarget>(mine, LaunchTarget.Server("10.0.0.1")), asked)
        asked.clear()
        for (press in Press.entries - Press.Starts) pressAll(LaunchTargets(server = true, world = true), press)
        assertEquals(emptyList(), asked, "nothing starts while something is in the way")
    }

    @Test
    fun `a tile has the sign of what a press comes to, lit under the pointer, and none where it starts nothing`() {
        val all = LaunchTargets(server = true, world = true)
        val pack = PackWorlds(worlds, servers)
        /** The colours of the corner of the first tile's picture where the sign stands. */
        fun sign(name: String, dark: Boolean, play: PackPlay?, over: Offset? = null): Set<Int> = render("play-$name", dark, pack, play = play, over = over)
            .let { shot -> buildSet { for (y in 116 until 136) for (x in 80 until 100) add(shot.getColor(x, y)) } }

        for (dark in listOf(true, false)) {
            val bare = sign("none", dark, null)
            assertEquals(1, bare.size, "nothing is on the picture")
            val signs = Press.entries.associateWith { sign(it.name, dark, PackPlay(all, it) {}) }
            assertTrue(signs.values.all { it.size > 1 }, "$signs")
            assertNotEquals(signs[Press.Starts], sign("lit", dark, PackPlay(all, Press.Starts) {}, over = Offset(300f, 110f)))
            assertNotEquals(signs[Press.Starts], signs[Press.Runs])
            assertEquals(bare, sign("no-world", dark, PackPlay(LaunchTargets(server = true), Press.Starts) {}), "the version has no way into a world")
        }
        render("play-narrow", true, pack, width = 380, play = PackPlay(all, Press.Starts) {}, statuses = mapOf("play.example.org" to ServerStatus.Online(4, 20, listOf("Steve"), 40)))
    }

    /** The work under way is named over the foot of the window, and over the last tiles too while they stood there. */
    @Test
    fun `at the end of the list the last tile is clear of what floats over the foot of the window`() {
        val many = PackWorlds(Shelf.Read(emptyList()), Shelf.Read(List(40) { Server("Server $it", "s$it.example.org") }))
        TestScene(width = 380, height = 460, density = Density(1f)) {
            NxThemed(Themes.default, dark = true) {
                CompositionLocalProvider(LocalTranslator provides translator("ru")) { PackWorldsView(many, grid = LazyGridState(firstVisibleItemIndex = 1000)) {} }
            }
        }.use { scene ->
            repeat(20) { scene.render(it * FRAME).close() }
            val last = scene.semantics { owners ->
                owners.flatMap { it.unmergedRootSemanticsNode.all() }.single { node -> node.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == "Server 39" } }.boundsInRoot.bottom
            }
            assertTrue(last <= 460 - FloatingRoom.value, "it ends at $last")
        }
    }

    @Test
    fun `one column still says what happened`() {
        val failed = render("narrow-unreadable", true, PackWorlds(Shelf.Unreadable, Shelf.Unread), width = 380)
        val waiting = render("narrow-unread", true, PackWorlds(), width = 380)
        assertNotEquals(waiting.colours(from = 0), failed.colours(from = 0))
    }

    private companion object {
        const val FRAME = 16_000_000L
    }
}
