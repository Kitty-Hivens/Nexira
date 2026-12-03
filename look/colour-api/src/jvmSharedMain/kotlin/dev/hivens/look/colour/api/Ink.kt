package dev.hivens.look.colour.api

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse

/**
 * The ink of the plane being drawn on: set by whatever draws a plane or a fill for what stands on it, and read by text,
 * glyphs and the marks a press leaves, so they read against what is under them. Unspecified outside any plane, where
 * the colour axis's main ink holds ([currentInk]).
 */
val LocalInk = compositionLocalOf { Color.Unspecified }

/** The ink of the plane being drawn on, or the colour axis's main ink outside any. */
@Composable
@ReadOnlyComposable
fun currentInk(): Color = LocalInk.current.takeOrElse { Colour.local.current.inkMain }
