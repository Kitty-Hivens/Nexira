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

    private fun keep(players: String, shipped: String): String =
        ResourcePackChoice.keep(players.toByteArray(), shipped.toByteArray()).decodeToString()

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
            keep(
                players = "fov:0.0\nresourcePacks:[\"mine.zip\"]\nincompatibleResourcePacks:[\"mine.zip\"]\n",
                shipped = "fov:1.0\nresourcePacks:[\"theirs.zip\"]\nlang:ru_ru\n",
            ),
        )
        assertEquals("resourcePacks:[\"a.zip\"]\n", keep(players = "fov:0.0\n", shipped = "resourcePacks:[\"a.zip\"]\n"))
    }

    @Test fun `bytes of another encoding come through as they were`() {
        val name = byteArrayOf(0xA7.toByte(), 0xCF.toByte())
        val players = "resourcePacks:[\"".toByteArray() + name + "\"]\n".toByteArray()
        assertContentEquals(players, ResourcePackChoice.keep(players, "resourcePacks:[]\n".toByteArray()))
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
