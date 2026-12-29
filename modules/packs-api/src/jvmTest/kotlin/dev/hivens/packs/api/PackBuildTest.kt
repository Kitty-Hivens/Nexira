package dev.hivens.packs.api

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PackBuildTest {
    @Test
    fun `the latest build is the one the source points at, and the first where it points at none`() {
        val listed = listOf(PackBuild("C"), PackBuild("B"), PackBuild("A"))
        assertEquals("C", listed.latest()?.key)
        assertEquals("B", listed.map { it.copy(servedAsLatest = it.versionNumber == "B") }.latest()?.key)
        assertNull(emptyList<PackBuild>().latest())
    }
}
