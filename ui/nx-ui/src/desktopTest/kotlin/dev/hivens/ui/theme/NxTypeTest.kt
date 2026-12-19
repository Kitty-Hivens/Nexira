package dev.hivens.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import dev.hivens.look.type.api.TextRole
import dev.hivens.look.type.api.Type
import dev.hivens.look.type.api.TypeAnswers
import dev.hivens.look.type.api.TypeFace
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import org.junit.jupiter.api.Tag

/**
 * The kit's text roles from the type axis: each in its role's face, its size, line height and tracking
 * the kit's own, so no look moves a layout by its metrics, and read where the text is drawn with nothing
 * set around it. An interface in a script the faces lack is drawn in the face the look has for it.
 */
@Tag("integration")
@OptIn(ExperimentalComposeUiApi::class)
class NxTypeTest {

    private val display = FontFamily.Cursive
    private val heading = FontFamily.Serif
    private val body = FontFamily.SansSerif
    private val script = FontFamily.Monospace

    /** A look with a face of its own for headings, a weight and a style, and one for any CJK string. */
    private val look = TypeAnswers.build {
        face = { role ->
            when (role) {
                TextRole.Display -> TypeFace.of(display)
                TextRole.Heading -> TypeFace.of(heading, FontWeight.Black, FontStyle.Italic)
                else -> TypeFace.of(body)
            }
        }
        forText = { text -> if (text.any { it.code > 0x2E80 }) TypeFace.of(script) else null }
    }

    private fun styles(t: Typography): List<Pair<TextRole, TextStyle>> = listOf(
        TextRole.Display to t.displayLarge, TextRole.Display to t.displayMedium, TextRole.Display to t.displaySmall,
        TextRole.Heading to t.headlineLarge, TextRole.Heading to t.headlineMedium, TextRole.Heading to t.headlineSmall,
        TextRole.Title to t.titleLarge, TextRole.Title to t.titleMedium, TextRole.Title to t.titleSmall,
        TextRole.Body to t.bodyLarge, TextRole.Body to t.bodyMedium, TextRole.Body to t.bodySmall,
        TextRole.Label to t.labelLarge, TextRole.Label to t.labelMedium, TextRole.Label to t.labelSmall,
    )

    @Composable
    private fun kit(): List<Pair<TextRole, TextStyle>> = listOf(
        TextRole.Display to NxType.displayLarge, TextRole.Display to NxType.displayMedium, TextRole.Display to NxType.displaySmall,
        TextRole.Heading to NxType.headlineLarge, TextRole.Heading to NxType.headlineMedium, TextRole.Heading to NxType.headlineSmall,
        TextRole.Title to NxType.titleLarge, TextRole.Title to NxType.titleMedium, TextRole.Title to NxType.titleSmall,
        TextRole.Body to NxType.bodyLarge, TextRole.Body to NxType.bodyMedium, TextRole.Body to NxType.bodySmall,
        TextRole.Label to NxType.labelLarge, TextRole.Label to NxType.labelMedium, TextRole.Label to NxType.labelSmall,
    )


    @Test
    fun `each group is drawn in its role's face, and no size, line height or tracking moves`() {
        var drawn: List<Pair<TextRole, TextStyle>>? = null
        compose {
            CompositionLocalProvider(Type.local provides look) { drawn = kit() }
        }
        val material = styles(Typography())
        assertNotNull(drawn).forEachIndexed { i, (role, style) ->
            val was = material[i].second
            assertEquals(was.fontSize, style.fontSize, "$role")
            assertEquals(was.lineHeight, style.lineHeight, "$role")
            assertEquals(was.letterSpacing, style.letterSpacing, "$role")
            val family = when (role) {
                TextRole.Display -> display
                TextRole.Heading -> heading
                else -> body
            }
            assertSame(family, style.fontFamily, "$role")
            assertEquals(if (role == TextRole.Heading) FontWeight.Black else was.fontWeight, style.fontWeight, "$role")
            assertEquals(if (role == TextRole.Heading) FontStyle.Italic else was.fontStyle, style.fontStyle, "$role")
        }
    }

    @Test
    fun `an interface in a script the faces lack is drawn in the look's face for it`() {
        val seen = HashMap<String, FontFamily?>()
        compose {
            CompositionLocalProvider(Type.local provides look) {
                ProvideInterfaceText("\u65e5\u672c\u8a9e") { seen["cjk"] = NxType.headlineSmall.fontFamily }
                ProvideInterfaceText("Latin") { seen["latin"] = NxType.headlineSmall.fontFamily }
                seen["none"] = NxType.headlineSmall.fontFamily
            }
        }
        assertSame(script, seen["cjk"])
        assertSame(heading, seen["latin"], "and keeps each role's own face where the script needs none")
        assertSame(heading, seen["none"], "and with no sample at all")
    }

    private fun compose(content: @Composable () -> Unit) {
        val scene = ImageComposeScene(8, 8, Density(1f), content = content)
        try {
            scene.render(0L).close()
        } finally {
            scene.close()
        }
    }
}
