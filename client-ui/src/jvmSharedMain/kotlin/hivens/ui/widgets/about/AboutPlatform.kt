package hivens.ui.widgets.about

import androidx.compose.runtime.Composable

/** The screen size and density, as the about card prints them. */
@Composable
internal expect fun rememberDisplayInfo(): String

/** The windowing and render backend in use, as the about card prints it. */
@Composable
internal expect fun rememberRendererInfo(): String
