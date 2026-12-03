package dev.hivens.ui.theme

import dev.hivens.ui.nx.NxText
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import dev.hivens.look.type.api.Type
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp

/**
 * Which face to draw [text] with, for text the app did not write: a track title
 * off a file's tags, a pack name, a filename, something typed into a widget. The
 * type axis answers it ([Type.forText]).
 *
 * Null means "whatever the style already says", which is the interface face for
 * all but a fraction of strings, so the common case changes nothing. A string that
 * face cannot cover is handed the face the look has for its script, which under nx
 * is the bundled CJK one, rather than leaving the bundle for the host's fonts, which
 * on a machine without a CJK font renders boxes.
 *
 * Asked per string rather than per locale on purpose: a Japanese track title
 * turns up in a Russian interface constantly, and it is the string that decides.
 */
@Composable
fun familyForText(text: String): FontFamily? = Type.forText(text)?.family()

@Preview
@Composable
private fun NexiraTypographyDarkPreview() = TypeScale(dark = true)

@Preview
@Composable
private fun NexiraTypographyLightPreview() = TypeScale(dark = false)

@Composable
private fun TypeScale(dark: Boolean) {
    Previewed(dark = dark) {
        Column(
            modifier            = Modifier.width(560.dp).background(NxColor.page).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            for ((role, style) in listOf(
                "Headline small" to NxType.headlineSmall,
                "Title large" to NxType.titleLarge,
                "Title medium" to NxType.titleMedium,
                "Title small" to NxType.titleSmall,
                "Body large" to NxType.bodyLarge,
                "Body medium" to NxType.bodyMedium,
                "Body small" to NxType.bodySmall,
                "Label large" to NxType.labelLarge,
                "Label medium" to NxType.labelMedium,
                "Label small" to NxType.labelSmall,
            )) {
                NxText("$role, the quick brown fox", style = style, color = NxInk.main)
            }
            NxText("Mono 0123456789 #3B6EA8", style = NxType.bodyMedium.copy(fontFamily = NxType.mono), color = NxInk.main)
        }
    }
}
