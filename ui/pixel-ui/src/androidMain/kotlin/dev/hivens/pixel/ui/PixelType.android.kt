package dev.hivens.pixel.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import dev.hivens.pixel.ui.generated.resources.Res
import dev.hivens.pixel.ui.generated.resources.monocraft
import dev.hivens.pixel.ui.generated.resources.press_start_2p
import org.jetbrains.compose.resources.Font

@Composable
actual fun titleFace(): FontFamily = FontFamily(Font(Res.font.press_start_2p))

@Composable
actual fun bodyFace(): FontFamily = FontFamily(Font(Res.font.monocraft))
