package dev.hivens.editor

import androidx.compose.ui.input.pointer.PointerIcon

/**
 * No pointer at all, for the moment a dragged ghost stands in for one. Not the look's to answer: the ghost is the
 * pointer then, whatever the look draws pointers like.
 *
 * It asked for an invisible pointer before, which on the desktop meant an empty picture built into a cursor through
 * the toolkit, and that is a windowing toolkit started to draw nothing. Whether there is a pointer at all is a
 * question the host's cursor contract answers outright, so this asks that instead.
 */
internal expect fun hiddenPointerIcon(): PointerIcon
