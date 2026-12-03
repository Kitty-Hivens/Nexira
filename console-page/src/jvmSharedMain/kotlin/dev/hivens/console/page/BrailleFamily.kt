package dev.hivens.console.page

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import dev.hivens.console.page.generated.resources.Res
import dev.hivens.console.page.generated.resources.dejavu_sans
import org.jetbrains.compose.resources.Font

/**
 * DejaVu Sans, bundled solely because it carries the full Braille block (U+2800)
 * at a uniform cell width. JetBrains Mono has none, so Braille art would tofu or
 * fall back to a random system font. Used only for the decorative Braille console
 * filler: all braille cells share one advance, so picture art stays aligned.
 */
@Composable
fun nexiraBrailleFamily(): FontFamily = FontFamily(Font(Res.font.dejavu_sans))
