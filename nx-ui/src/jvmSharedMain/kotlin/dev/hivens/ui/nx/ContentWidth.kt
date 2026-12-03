package dev.hivens.ui.nx

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * How wide a reading column is allowed to get before the surplus becomes margin instead of stretch.
 *
 * A centre that takes every pixel a wider window gains, 1586dp at 1920 and 2226dp at 2560, keeps a card, a button or a
 * field at its height while its width tracks the monitor: a row reaches 16:1 that way, and a search field 52:1, at which
 * point it reads as a divider rather than a field. Sits just above the centre width of a 1920 window on purpose, so
 * nothing changes at or below FHD and only a genuinely wide screen sees the cap.
 */
val ContentMaxWidth: Dp = 1600.dp
