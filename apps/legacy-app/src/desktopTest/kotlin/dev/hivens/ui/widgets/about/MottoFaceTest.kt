package dev.hivens.ui.widgets.about

import dev.hivens.ui.generated.resources.Res
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.skia.Data
import org.jetbrains.skia.FontMgr
import java.util.Properties
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Every character of the motto, in every language the launcher speaks, is drawn by the face it is written in.
 *
 * The Japanese face carries the motto's own characters and nothing else, so a motto changed in `ja.properties` without
 * cutting the face again would draw as empty boxes, and nothing but this would say so.
 */
@OptIn(ExperimentalResourceApi::class)
class MottoFaceTest {

    private fun motto(language: String): String {
        val words = Properties()
        javaClass.getResourceAsStream("/i18n/nexira/$language.properties")!!.reader(Charsets.UTF_8).use(words::load)
        return words.getProperty("aboutDescription")
    }

    private fun missing(face: String, text: String): List<Char> {
        val typeface = FontMgr.default.makeFromData(Data.makeFromBytes(runBlocking { Res.readBytes("font/$face") }))!!
        return text.filter { !it.isWhitespace() && typeface.getUTF32Glyph(it.code) == 0.toShort() }.toList()
    }

    @Test
    fun `the motto in every language has every character in its face`() {
        listOf("ru", "en", "de").forEach { language ->
            val gaps = missing("marck_script.ttf", motto(language))
            assertTrue(gaps.isEmpty(), "Marck Script has no $gaps for the $language motto")
        }
        val gaps = missing("yuji_syuku_motto.ttf", motto("ja"))
        assertTrue(gaps.isEmpty(), "the cut of Yuji Syuku has no $gaps: cut it again from the motto, see mottoFace")
    }
}
