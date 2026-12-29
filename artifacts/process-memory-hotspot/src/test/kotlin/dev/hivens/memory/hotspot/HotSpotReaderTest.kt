package dev.hivens.memory.hotspot

import dev.hivens.memory.ManagedReader
import dev.hivens.memory.MemoryReport
import kotlin.test.Test
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class HotSpotReaderTest {

    @Test
    fun `the reader is found on the class path, and says what no other runtime does`() {
        assertIs<HotSpotReader>(ManagedReader.found)
        val report = MemoryReport.collect()
        assertTrue(report.pools.isNotEmpty() && report.collectors.isNotEmpty())
        assertTrue(assertNotNull(report.classesLoaded) > 0)
        assertTrue(assertNotNull(report.uptimeMs) > 0)
        assertTrue(report.ergonomics.any { it.first == "MaxHeapSize" })
    }
}
