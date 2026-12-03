package dev.hivens.pixel.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import dev.hivens.pixel.ui.generated.resources.Res
import dev.hivens.pixel.ui.generated.resources.monocraft
import dev.hivens.pixel.ui.generated.resources.press_start_2p
import org.jetbrains.compose.resources.Font

/** The face of titles: Press Start 2P, eight pixels to its grid. */
@Composable
fun titleFace(): FontFamily = FontFamily(Font(Res.font.press_start_2p))

/** The face of names and small print: Monocraft. */
@Composable
fun bodyFace(): FontFamily = FontFamily(Font(Res.font.monocraft))
