package dev.hivens.memory

import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class AnyRuntimeTest {

    @Test
    fun `with no reader on the class path the heap and the threads are still told, and the rest is left out`() {
        assertSame(AnyRuntime, ManagedReader.found)
        val report = MemoryReport.collect(withNativeCategories = true)
        assertTrue(report.heap.committedMb > 0 && report.threads > 0)
        assertNull(report.uptimeMs)
        assertNull(report.classesLoaded)
        assertTrue(report.collectors.isEmpty() && report.nativeCategories.isEmpty())
    }
}
