package dev.hivens.xodus

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/** With no bound of its own Xodus takes half of the maximum heap, which the launcher leaves uncapped. */
class XodusConfigTest {

    @Test
    fun `the page cache is bounded in bytes and not by a share of the heap`() {
        assertEquals(XODUS_CACHE_BYTES, xodusConfig().memoryUsage)
    }

    @Test
    fun `management is off`() {
        assertFalse(xodusConfig().isManagementEnabled)
    }
}
