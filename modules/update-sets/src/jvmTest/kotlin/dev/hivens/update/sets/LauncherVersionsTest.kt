package dev.hivens.update.sets

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** How launcher versions order, which decides what an installed launcher takes as an update. */
class LauncherVersionsTest {

    private fun newer(a: String, b: String) = LauncherVersions.compare(a, b) > 0

    @Test
    fun `a nightly numbered by its UTC stamp outranks every nightly numbered by the commit count`() {
        assertTrue(newer("2.4.9-nightly202612030300", "2.4.9-nightly4590"))
        assertTrue(newer("2.4.9-nightly202612030300", "2.4.9-nightly9999999"))
        assertTrue(newer("2.4.9-nightly202612040300", "2.4.9-nightly202612030300"))
        assertTrue(newer("2.4.9-nightly202612030301", "2.4.9-nightly202612030300"))
    }

    @Test
    fun `the base decides first, then the tier, then the number`() {
        assertTrue(newer("2.4.10", "2.4.9"))
        assertTrue(newer("2.4.9", "2.4.9-nightly202612030300"))
        assertTrue(newer("2.4.9-nightly4590", "2.4.9-rc2"))
        assertTrue(newer("2.4.9-rc10", "2.4.9-rc2"))
        assertTrue(newer("2.4.9-beta1", "2.4.9-alpha9"))
        assertTrue(newer("2.4.9-preview", "2.4.8"))
    }
    @Test
    fun `a digit run longer than a Long still compares instead of throwing`() {
        // A stamp with seconds and a counter is 20 digits: toLong() threw on it and the whole update check failed.
        assertTrue(newer("2.4.9-nightly20261203030000000001", "2.4.9-nightly20261203030000000000"))
        assertTrue(newer("2.4.9-nightly100000000000000000000", "2.4.9-nightly99999999999999999999"))
        assertTrue(newer("2.4.9-nightly99999999999999999999", "2.4.9-nightly202612030300"))
        assertEquals(0, LauncherVersions.compare("2.4.9-rc007", "2.4.9-rc7"))
    }

    @Test
    fun `build metadata after a plus neither breaks the base nor decides the order`() {
        assertEquals(0, LauncherVersions.compare("2.5.1+build.7", "2.5.1"))
        assertTrue(newer("2.5.1+build.7", "2.5.0"))
        assertTrue(newer("2.5.1-rc2+abc", "2.5.1-rc1"))
        assertTrue(newer("2.5.1", "2.5.1-rc2+abc"))
    }

    @Test
    fun `missing segments count as zero and a git-describe tail ranks after its tag`() {
        assertEquals(0, LauncherVersions.compare("2.5", "2.5.0"))
        assertTrue(newer("2.5.0.1", "2.5"))
        assertTrue(newer("2.4.0-beta4-17-g5c1a7ee", "2.4.0-beta4"))
        assertTrue(newer("2.4.0-beta5", "2.4.0-beta4-17-g5c1a7ee"))
    }

    @Test
    fun `the order is antisymmetric and transitive over a mixed ladder`() {
        val ladder = listOf(
            "2.4.8", "2.4.9-preview", "2.4.9-alpha2", "2.4.9-beta1", "2.4.9-beta4-17-g5c1a7ee", "2.4.9-beta20",
            "2.4.9-rc2", "2.4.9-rc10", "2.4.9-nightly4590", "2.4.9-nightly202612030300", "2.4.9", "2.4.10",
        )
        for (i in ladder.indices) for (j in ladder.indices) {
            val expected = i.compareTo(j).coerceIn(-1, 1)
            assertEquals(expected, LauncherVersions.compare(ladder[i], ladder[j]).coerceIn(-1, 1), "${ladder[i]} vs ${ladder[j]}")
        }
    }
}
