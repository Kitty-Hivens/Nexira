package dev.hivens.console.page

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily

/**
 * DejaVu Sans, bundled solely because it carries the full Braille block (U+2800)
 * at a uniform cell width. JetBrains Mono has none, so Braille art would tofu or
 * fall back to a random system font. Used only for the decorative Braille console
 * filler: all braille cells share one advance, so picture art stays aligned.
 * A desktop draws in its monospace face until this one is read.
 */
@Composable
expect fun nexiraBrailleFamily(): FontFamily
