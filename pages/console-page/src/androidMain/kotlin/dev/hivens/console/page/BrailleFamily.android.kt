package dev.hivens.console.page

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import dev.hivens.console.page.generated.resources.Res
import dev.hivens.console.page.generated.resources.dejavu_sans
import org.jetbrains.compose.resources.Font

@Composable
actual fun nexiraBrailleFamily(): FontFamily = FontFamily(Font(Res.font.dejavu_sans))
