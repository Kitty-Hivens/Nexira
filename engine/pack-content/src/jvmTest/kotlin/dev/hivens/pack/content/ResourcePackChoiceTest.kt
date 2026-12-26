package dev.hivens.pack.content

import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ResourcePackChoiceTest {

    private val dir: Path = createTempDirectory("resource-pack-choice")

    @AfterTest fun cleanup() {
        dir.toFile().deleteRecursively()
    }

    private fun merge(players: String, shipped: String, before: List<String>?, othersArePlayers: Boolean = false): String =
        ResourcePackChoice.merge(players.toByteArray(), shipped.toByteArray(), before, othersArePlayers).decodeToString()

    @Test fun `a file is named without the prefix newer games give it`() {
        assertEquals(
            listOf("vanilla", "§6Gold's.zip"),
            ResourcePackChoice.selectedIn("fov:0.0\r\nresourcePacks:[\"vanilla\",\"file/§6Gold\\u0027s.zip\"]\r\nlang:en_us\r\n".toByteArray()),
        )
        assertEquals(listOf("Old.zip"), ResourcePackChoice.selectedIn("resourcePacks:[\"Old.zip\"]".toByteArray()))
        assertEquals(emptyList(), ResourcePackChoice.selectedIn("resourcePacks:[]".toByteArray()))
    }

    @Test fun `no line and a broken one select nothing that is known`() {
        assertNull(ResourcePackChoice.selectedIn("fov:0.0\nincompatibleResourcePacks:[]\n".toByteArray()))
        assertNull(ResourcePackChoice.selectedIn("resourcePacks:[\"a.zip\"".toByteArray()))
    }

    @Test fun `the selection is the player's and the rest is the build's`() {
        assertEquals(
            "fov:1.0\nresourcePacks:[\"mine.zip\"]\nlang:ru_ru\nincompatibleResourcePacks:[\"mine.zip\"]\n",
            merge(
                players = "fov:0.0\nresourcePacks:[\"mine.zip\"]\nincompatibleResourcePacks:[\"mine.zip\"]\n",
                shipped = "fov:1.0\nresourcePacks:[\"theirs.zip\"]\nlang:ru_ru\n",
                before = listOf("theirs.zip"),
            ),
        )
        assertEquals("resourcePacks:[\"a.zip\"]\n", merge(players = "fov:0.0\n", shipped = "resourcePacks:[\"a.zip\"]\n", before = listOf("a.zip")))
    }

    @Test fun `a build that selects other packs than the one before has its selection, over the player's other options`() {
        val players = "fov:0.0\r\nresourcePacks:[\"mine.zip\"]\r\nlang:ru_ru\r\n"
        val shipped = "fov:1.0\nresourcePacks:[\"new.zip\"]\n"
        val taken = "fov:0.0\r\nresourcePacks:[\"new.zip\"]\r\nlang:ru_ru\r\n"
        assertEquals(taken, merge(players, shipped, before = listOf("old.zip"), othersArePlayers = true))
        assertEquals(players, merge(players, shipped, before = listOf("new.zip"), othersArePlayers = true))
        assertEquals(shipped, merge(players, shipped, before = listOf("old.zip")))
    }

    @Test fun `with nothing kept of the build before, the player's selection stays`() {
        val players = "fov:0.0\nresourcePacks:[\"mine.zip\"]\n"
        val shipped = "fov:1.0\nresourcePacks:[\"new.zip\"]\n"
        assertEquals(players, merge(players, shipped, before = null, othersArePlayers = true))
        assertEquals("fov:1.0\nresourcePacks:[\"mine.zip\"]\n", merge(players, shipped, before = null))
    }

    @Test fun `a build that says nothing of the selection leaves the player's, whatever is known of the one before`() {
        for (before in listOf(null, listOf("old.zip"))) {
            assertEquals("fov:1.0\nresourcePacks:[\"mine.zip\"]\n", merge("resourcePacks:[\"mine.zip\"]\n", "fov:1.0\n", before))
        }
    }

    @Test fun `bytes of another encoding come through as they were`() {
        val name = byteArrayOf(0xA7.toByte(), 0xCF.toByte())
        val players = "resourcePacks:[\"".toByteArray() + name + "\"]\n".toByteArray()
        assertContentEquals(players, ResourcePackChoice.merge(players, "resourcePacks:[]\n".toByteArray(), before = emptyList(), othersArePlayers = false))
    }

    @Test fun `what a build selects is kept, and nothing is not the same as unknown`() {
        assertNull(ResourcePackChoice.ofBuild(dir))
        ResourcePackChoice.recordBuild(dir, emptyList())
        assertEquals(emptyList(), ResourcePackChoice.ofBuild(dir))
        ResourcePackChoice.recordBuild(dir, listOf("vanilla", "§6a.zip"))
        assertEquals(listOf("vanilla", "§6a.zip"), ResourcePackChoice.ofBuild(dir))
    }

    @Test fun `a pack is taken out of the selection, and a file that would not come through whole is left`() {
        fun without(options: String) = ResourcePackChoice.without(options.toByteArray(), setOf("§6a.zip")).decodeToString()
        assertEquals("a:1\r\nresourcePacks:[\"b.zip\"]\r\n", without("a:1\r\nresourcePacks:[\"§6a.zip\",\"b.zip\"]\r\n"))
        assertEquals("resourcePacks: [ \"b.zip\" ]", without("resourcePacks: [ \"b.zip\" ]"))
        val legacy = "resourcePacks:[\"a.zip\",\"".toByteArray() + 0xCF.toByte() + "\"]".toByteArray()
        assertContentEquals(legacy, ResourcePackChoice.without(legacy, setOf("a.zip")))
    }
}
