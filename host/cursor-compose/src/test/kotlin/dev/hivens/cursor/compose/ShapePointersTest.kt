package dev.hivens.cursor.compose

import androidx.compose.ui.input.pointer.PointerIcon
import dev.hivens.cursor.api.CursorShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The table read both ways, and the two promises the thing rests on: one instance per shape, and nothing of AWT's in
 * the signatures. Both are cheap to check and silent when broken, which is the pair worth a test.
 */
class ShapePointersTest {

    @Test
    fun `every shape the contract has asks for itself and comes back as itself`() {
        CursorShape.entries.forEach { shape ->
            assertEquals(shape, shapeOf(shape.pointer), "$shape")
        }
    }

    @Test
    fun `a shape asks with the same pointer every time`() {
        CursorShape.entries.forEach { shape -> assertSame(shape.pointer, shape.pointer, "$shape") }
    }

    @Test
    fun `a pointer that is not ours names no shape`() {
        assertNull(shapeOf(PointerIcon.Default))
        assertNull(shapeOf(PointerIcon.Hand))
        assertNull(shapeOf(NoPointer))
        assertNull(shapeOf(object : PointerIcon {}))
    }

    /**
     * The whole reason this artifact exists rather than a table of AWT cursor kinds. A signature that named
     * `java.awt.Cursor` would put `java.desktop` back in front of everything that asks for a pointer.
     */
    @Test
    fun `nothing here names AWT`() {
        val signatures = listOf(ShapePointer::class.java, NoPointer::class.java)
            .flatMap { type -> type.declaredMethods.map { it.toGenericString() } + type.declaredFields.map { it.toGenericString() } }
        val wrong = signatures.filter { it.contains("java.awt", ignoreCase = true) }
        assertTrue(wrong.isEmpty(), "a pointer of ours names $wrong")
    }
}
