package dev.hivens.mottie

import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.jupiter.api.Tag

@Tag("integration")
class MarkTest {
    private fun mark(end: String) = """<svg viewBox="0 0 24 24" stroke="currentColor"$end<circle cx="12" cy="12" r="5"/></svg>"""

    @Test
    fun `a mark is read though its first tag ends with a sign too many`() {
        listOf(">", "]>", "\\>").forEach { assertNotNull(document(mark(it)), it) }
    }

    @Test
    fun `what is no mark is none`() {
        assertNull(document("not a picture"))
    }
}
