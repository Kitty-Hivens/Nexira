package dev.hivens.about.page

import dev.hivens.about.page.generated.resources.Res
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import java.util.Properties
import kotlin.test.Test
import org.junit.jupiter.api.Tag
import kotlin.test.assertTrue

/**
 * Every character the About page writes by hand, in every language the launcher speaks, is drawn by the face it is
 * written in: the motto and the two lines of thanks to the player.
 *
 * The Japanese face carries those lines' own characters and nothing else, so a line changed in `ja.properties` without
 * cutting the face again would draw as empty boxes, and nothing but this would say so.
 */
@Tag("integration")
@OptIn(ExperimentalResourceApi::class)
class ScriptFaceTest {

    private val handwritten = listOf("aboutDescription", "aboutThanksUsersLead", "aboutThanksUsersWhy")

    private fun words(language: String): Properties = Properties().also { words ->
        javaClass.getResourceAsStream("/i18n/${AboutPageModule.ID}/$language.properties")!!.reader(Charsets.UTF_8).use(words::load)
    }

    private fun missing(face: String, text: String): List<Char> {
        val typeface = FontMgr.default.makeFromData(Data.makeFromBytes(runBlocking { Res.readBytes("font/$face") }))!!
        return text.filter { !it.isWhitespace() && typeface.getUTF32Glyph(it.code) == 0.toShort() }.toList()
    }

    /** A signature is written in the Latin face in every language, so every name signed has to be in it. */
    @Test
    fun `every name signed under the colophon has every character in the Latin face`() {
        (listOf(CREATOR_SIGNATURE) + TESTERS).forEach { name ->
            val gaps = missing("marck_script.ttf", name)
            assertTrue(gaps.isEmpty(), "Marck Script has no $gaps for the signature $name")
        }
    }

    @Test
    fun `every handwritten line in every language has every character in its face`() {
        listOf("ru", "en", "de", "ja").forEach { language ->
            val face = if (language == "ja") "yuji_syuku_motto.ttf" else "marck_script.ttf"
            val words = words(language)
            handwritten.forEach { key ->
                val line = words.getProperty(key)
                assertTrue(line != null, "$language.properties has no $key")
                val gaps = missing(face, line)
                assertTrue(gaps.isEmpty(), "$face has no $gaps for $key in $language: see scriptFace for the cut")
            }
        }
    }
}
