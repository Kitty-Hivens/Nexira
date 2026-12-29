package dev.hivens.loader.cleanroom

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CleanroomLoaderTest {

    /** A person whose device has no natives for the game is sent to it, so it answers for the one version it runs. */
    @Test
    fun `it moves its own version of the game onto LWJGL 3 and no other`() {
        assertTrue(CleanroomLoader.movesToLwjgl3("1.12.2"))
        assertFalse(CleanroomLoader.movesToLwjgl3("1.7.10"))
    }

    @Test
    fun `it is offered for the one version of the game it runs`() {
        assertTrue(CleanroomLoader.serves("1.12.2"))
        for (mc in listOf("1.12", "1.7.10", "1.20.1", "")) assertFalse(CleanroomLoader.serves(mc), mc)
    }
}
