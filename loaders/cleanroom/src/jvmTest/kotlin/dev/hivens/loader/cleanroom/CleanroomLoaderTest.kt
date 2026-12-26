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
}
