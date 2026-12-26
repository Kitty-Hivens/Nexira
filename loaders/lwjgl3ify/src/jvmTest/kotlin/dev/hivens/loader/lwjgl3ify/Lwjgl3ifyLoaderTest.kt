package dev.hivens.loader.lwjgl3ify

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Lwjgl3ifyLoaderTest {

    /** A person whose device has no natives for the game is sent to it, so it answers for the one version it runs. */
    @Test
    fun `it moves its own version of the game onto LWJGL 3 and no other`() {
        assertTrue(Lwjgl3ifyLoader.movesToLwjgl3("1.7.10"))
        assertFalse(Lwjgl3ifyLoader.movesToLwjgl3("1.12.2"))
    }
}
