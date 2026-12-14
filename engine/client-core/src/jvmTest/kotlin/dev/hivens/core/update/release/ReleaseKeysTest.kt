package dev.hivens.core.update.release

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ReleaseKeysTest {
    @Test
    fun `every trusted release key is an EC key and its id is used once`() {
        assertTrue(ReleaseKeys.trusted.isNotEmpty())
        ReleaseKeys.trusted.forEach { assertEquals(KEY_ALGORITHM, it.key.algorithm, it.id) }
        assertEquals(ReleaseKeys.trusted.size, ReleaseKeys.trusted.map { it.id }.toSet().size)
    }
}
