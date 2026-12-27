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

/**
 * The air a screen keeps between its content and its own edge.
 *
 * It is the measure the things on a screen line up against: a header and the list under it take
 * the same inset and therefore the same edges, and a screen that writes its own number instead
 * lines up with nothing. Wide enough for a scrollbar to stand in it with air on both sides, which
 * is how a list keeps its bar beside its content rather than over it, without the bar reaching
 * outside the thing that draws it.
 */
val ContentInset: Dp = 24.dp

/**
 * The air a page's list leaves after its last row, as the end padding of its content.
 *
 * What floats over the foot of the window, the pill that names the work under way above all, lies over whatever is there,
 * and a row at the end of a list has nowhere left to be scrolled to from under it.
 */
val FloatingRoom: Dp = 96.dp
