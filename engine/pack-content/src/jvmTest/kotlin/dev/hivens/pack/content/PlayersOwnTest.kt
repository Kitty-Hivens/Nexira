package dev.hivens.pack.content

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlayersOwnTest {

    @Test fun `a world is a folder of saves`() {
        assertEquals("saves/Hub", PlayersOwn.worldOf("saves/Hub/region/r.0.0.mca"))
        assertNull(PlayersOwn.worldOf("saves/readme.txt"))
        assertNull(PlayersOwn.worldOf("config/saves/x"))
    }

    @Test fun `only worlds that stand are named`() {
        val dir = Files.createTempDirectory("own")
        Files.createDirectories(dir.resolve("saves/Hub"))
        assertEquals(setOf("saves/Hub"), PlayersOwn.worldsIn(dir, listOf("saves/Hub/level.dat", "saves/New/level.dat", "mods/a.jar")))
    }
}
