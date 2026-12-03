package dev.hivens.core.update.release

import kotlin.test.Test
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
}
