package dev.hivens.notices

import org.gradle.api.GradleException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ThirdPartyTaskTest {

    private val entries = listOf(
        CatalogueEntry("io.ktor:", "Ktor", "Apache-2.0", null),
        CatalogueEntry("org.lwjgl:", "LWJGL", "BSD-3-Clause", null),
        CatalogueEntry("org.lwjgl:lwjgl-sdl", "SDL3", "BSD-3-Clause AND Zlib", null),
    )

    @Test
    fun `the artifacts of one library are one row, with every version shipped`() {
        val rows = libraryRows(listOf("io.ktor:ktor-client-core:3.6.3", "io.ktor:ktor-http:3.6.3", "io.ktor:ktor-io:3.6.2"), entries)
        assertEquals(1, rows.size)
        assertEquals("Ktor", rows.single()["name"])
        assertEquals(listOf("3.6.2", "3.6.3"), rows.single()["versions"])
        assertEquals(listOf("io.ktor:ktor-client-core", "io.ktor:ktor-http", "io.ktor:ktor-io"), rows.single()["artifacts"])
    }

    @Test
    fun `the longest match names a library`() {
        val rows = libraryRows(listOf("org.lwjgl:lwjgl:3.4.3", "org.lwjgl:lwjgl-sdl:3.4.3"), entries)
        assertEquals(setOf("LWJGL", "SDL3"), rows.map { it["name"] }.toSet())
    }

    @Test
    fun `a library the catalogue does not name fails, by its coordinates`() {
        val failure = assertFailsWith<GradleException> { libraryRows(listOf("com.example:thing:1.0", "io.ktor:ktor-io:3.6.3"), entries) }
        assertTrue("com.example:thing:1.0" in failure.message.orEmpty())
    }

    @Test
    fun `a module's components carry the module they come from`() {
        val components = moduleComponents(":look:type-nx", """{ "components": [ { "kind": "font", "name": "Roboto Flex", "license": "OFL-1.1" } ] }""")
        assertEquals(":look:type-nx", components.single()["module"])
        assertEquals("Roboto Flex", components.single()["name"])
    }
}
