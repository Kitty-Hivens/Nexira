package hivens.sky

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import hivens.sky.generated.resources.Res
import hivens.sky.generated.resources.monocraft
import hivens.sky.generated.resources.press_start_2p
import org.jetbrains.compose.resources.Font

/** The face of titles: Press Start 2P, eight pixels to its grid. */
@Composable
internal fun titleFace(): FontFamily = FontFamily(Font(Res.font.press_start_2p))

/** The face of names and small print: Monocraft. */
@Composable
internal fun bodyFace(): FontFamily = FontFamily(Font(Res.font.monocraft))
