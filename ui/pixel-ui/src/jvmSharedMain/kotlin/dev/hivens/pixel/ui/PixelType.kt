package dev.hivens.pixel.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily

/** The face of titles: Press Start 2P, eight pixels to its grid. A desktop draws in its default face until this one is read. */
@Composable
expect fun titleFace(): FontFamily

/** The face of names and small print: Monocraft, read as [titleFace] is. */
@Composable
expect fun bodyFace(): FontFamily
