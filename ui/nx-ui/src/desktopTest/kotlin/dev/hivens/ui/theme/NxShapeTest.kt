package dev.hivens.ui.theme

import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import dev.hivens.toolkit.compose.TestScene
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.hivens.look.preview.NeutralTheme
import dev.hivens.look.shape.api.Shape
import dev.hivens.look.shape.api.ShapeAnswers
import dev.hivens.look.shape.rounded.roundedShapeAnswers
import dev.hivens.ui.surface.PolygonShape
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import org.junit.jupiter.api.Tag

/**
 * The kit's corners from the shape axis's roles, read where they are drawn: what the provider answers,
 * whose numbers are its own to hold. A role answered in another family than corners reads as the base
 * answer, and the answers are made once.
 */
@Tag("integration")
class NxShapeTest {

    /** The kit's six roles as they read where [answers] is the look. */
    @OptIn(ExperimentalComposeUiApi::class)
    private fun roles(answers: ShapeAnswers): List<Any> {
        val seen = ArrayList<Any>()
        val scene = TestScene(width = 8, height = 8, density = Density(1f)) {
            CompositionLocalProvider(Shape.local provides answers) {
                seen.addAll(listOf(NxShapes.tooltip, NxShapes.control, NxShapes.card, NxShapes.sheet, NxShapes.dialog, NxShapes.capsule))
            }
        }
        try {
            scene.render(0L)
        } finally {
            scene.close()
        }
        return seen
    }

    @Test
    fun `the kit's corners are the ones the provider answers`() {
        val rounded = roundedShapeAnswers()
        assertEquals(listOf<Any>(rounded.tooltip, rounded.control, rounded.card, rounded.sheet, rounded.dialog, rounded.capsule), roles(rounded))
    }

    @Test
    fun `each slot is the role it stands for, in any family of corners`() {
        val answers = ShapeAnswers.build {
            tooltip = CutCornerShape(2.dp)
            control = CutCornerShape(3.dp)
            card = RoundedCornerShape(5.dp)
            sheet = RoundedCornerShape(7.dp)
            dialog = CutCornerShape(9.dp)
        }
        val shapes = roles(answers)
        assertSame(answers.tooltip, shapes[0])
        assertSame(answers.control, shapes[1])
        assertSame(answers.card, shapes[2])
        assertSame(answers.sheet, shapes[3])
        assertSame(answers.dialog, shapes[4])
    }

    @Test
    fun `a role that is not a corner shape leaves its slot at the base answer`() {
        val answers = ShapeAnswers.build {
            card = PolygonShape(points = 6, innerRadius = 1f, rounding = 0f, smoothing = 0f)
            dialog = RectangleShape
        }
        val shapes = roles(answers)
        assertSame(ShapeAnswers.BASE.card, shapes[2])
        assertSame(ShapeAnswers.BASE.dialog, shapes[4])
        assertSame(ShapeAnswers.BASE.control, shapes[1])
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `a mark is cut by the share a card's corner makes, whatever its own size`() {
        val density = Density(2f)
        fun markCorner(card: RoundedCornerShape, side: Float): Float {
            var corner = -1f
            val scene = TestScene(width = 8, height = 8, density = density) {
                CompositionLocalProvider(Shape.local provides ShapeAnswers.build { this.card = card }) {
                    corner = NxShapes.mark.topStart.toPx(Size(side, side), density)
                }
            }
            try {
                scene.render(0L)
            } finally {
                scene.close()
            }
            return corner
        }
        assertEquals(8f, markCorner(RoundedCornerShape(4.dp), 100f), 0.001f)
        assertEquals(16f, markCorner(RoundedCornerShape(4.dp), 200f), 0.001f)
        assertEquals(24f, markCorner(RoundedCornerShape(12.dp), 100f), 0.001f)
    }

    @Test
    fun `the answers are made once, so a role is the same value wherever it is read`() {
        assertSame(roundedShapeAnswers(), roundedShapeAnswers())
        assertEquals(RoundedCornerShape(0.dp), ShapeAnswers.BASE.card, "the base is not the shipped corners")
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test
    fun `a component drawn in an nx theme reads the shipped corners, and the kit follows the look around it`() {
        val seen = LinkedHashMap<String, Any?>()
        val own = ShapeAnswers.build { card = RoundedCornerShape(3.dp) }
        val scene = TestScene(width = 8, height = 8, density = Density(1f)) {
            NxThemed(NeutralTheme) {
                seen["card"] = Shape.card
                seen["plate"] = plateOutline
                seen["medium"] = NxShapes.card
            }
            CompositionLocalProvider(Shape.local provides own) {
                seen["bridged"] = NxShapes.card
            }
            seen["outside"] = Shape.card
        }
        try {
            scene.render(0L)
        } finally {
            scene.close()
        }
        val rounded = roundedShapeAnswers()
        assertSame(rounded.card, seen["card"])
        assertSame(rounded.plate, seen["plate"])
        assertSame(rounded.card, seen["medium"])
        assertSame(own.card, seen["bridged"])
        assertSame(ShapeAnswers.BASE.card, seen["outside"], "outside any look the base answers")
    }
}
