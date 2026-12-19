package dev.hivens.look.type.nx

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.Font as FontFace
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import dev.hivens.look.type.nx.generated.resources.Res
import dev.hivens.look.type.nx.generated.resources.jetbrains_mono_bold
import dev.hivens.look.type.nx.generated.resources.jetbrains_mono_medium
import dev.hivens.look.type.nx.generated.resources.jetbrains_mono_regular
import dev.hivens.look.type.nx.generated.resources.jetbrains_mono_semibold
import dev.hivens.look.type.nx.generated.resources.noto_cjk_jp
import dev.hivens.look.type.nx.generated.resources.roboto_flex_bold
import dev.hivens.look.type.nx.generated.resources.roboto_flex_medium
import dev.hivens.look.type.nx.generated.resources.roboto_flex_regular
import dev.hivens.look.type.nx.generated.resources.roboto_flex_semibold
import java.util.concurrent.ConcurrentHashMap
import org.jetbrains.compose.resources.Font

@Composable
internal actual fun nexiraSansFamily(): FontFamily = familyOf(
    listOf(
        Font(Res.font.roboto_flex_regular,  FontWeight.Normal),
        Font(Res.font.roboto_flex_medium,   FontWeight.Medium),
        Font(Res.font.roboto_flex_semibold, FontWeight.SemiBold),
        Font(Res.font.roboto_flex_bold,     FontWeight.Bold),
    ),
)

@Composable
internal actual fun nexiraMonoFamily(): FontFamily = familyOf(
    listOf(
        Font(Res.font.jetbrains_mono_regular,  FontWeight.Normal),
        Font(Res.font.jetbrains_mono_medium,   FontWeight.Medium),
        Font(Res.font.jetbrains_mono_semibold, FontWeight.SemiBold),
        Font(Res.font.jetbrains_mono_bold,     FontWeight.Bold),
    ),
)

/**
 * One family per set of faces however often it is asked for: the kit asks a role's family where each text is drawn,
 * and a family per call is a font-resolver cache entry per call (see [cjkFamilies]).
 */
private fun familyOf(fonts: List<FontFace>): FontFamily = families.computeIfAbsent(fonts) { FontFamily(it) }

private val families = ConcurrentHashMap<List<FontFace>, FontFamily>()

// Android reads a face from the assets itself, where text is first laid out in it.
internal actual fun readFaces() = Unit

@Composable
internal actual fun nexiraCjkFamily(): FontFamily {
    val face = Font(Res.font.noto_cjk_jp, FontWeight.Normal)
    return cjkFamilies.computeIfAbsent(face) { FontFamily(it) }
}

/**
 * The family of each face [nexiraCjkFamily] was handed, one once the font is read. A family is a cache
 * key in the font resolver, and `familyForText` is asked inside `Text` parameters that recompose with the
 * playback position, five times a second: a family per call turned a 7.8 MB face into an unbounded set of
 * registered typefaces. That is heap on Linux and a native font object per entry on macOS.
 */
private val cjkFamilies = ConcurrentHashMap<FontFace, FontFamily>()
