package dev.hivens.launcher.util

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class InstanceDirNameTest {

    private val id = "0f8c2a51-7d3e-4b6a-9c1d-2e4f6a8b0c1d"

    @Test
    fun `a long name never pushes the id out`() {
        val name = instanceDirName("A".repeat(200), id)

        assertTrue(name.endsWith("-$id"), name)
        assertTrue(name.length <= 96, "still bounded: ${name.length}")
    }

    /** Every letter that was not Latin became an underscore, and the folder opened was one nobody could recognise. */
    @Test
    fun `a name keeps its letters and loses what a file system does not take`() {
        fun named(name: String) = instanceDirName(name, id, encodes = { true }).removeSuffix("-$id")

        assertEquals("Create (без контента)", named("Create (без контента)"))
        assertEquals("工業 2.0", named(" 工業 2.0"))
        assertEquals("a_b_c_d_", named("a/b\\c:d?"))
        assertEquals("a".repeat(58), named("a".repeat(58) + "\uD840\uDC0B"), "no half of a character is left at the bound")
    }

    /** A game started in a folder its Java cannot name finds neither its natives nor its files. */
    @Test
    fun `letters the system cannot hand to a game are replaced, and two such names keep their own directories`() {
        val other = "7a1b3c5d-9e2f-4a6b-8c0d-1e3f5a7b9c2d"

        fun ascii(name: String, id: String) = instanceDirName(name, id, encodes = { false })
        assertNotEquals(ascii("Индустриальная", id), ascii("Технологичнаяя", other))
        assertEquals("______________-$id", ascii("Индустриальная", id))
    }
}
