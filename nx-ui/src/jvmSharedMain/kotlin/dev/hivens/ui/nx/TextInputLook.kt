package dev.hivens.ui.nx

import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import dev.hivens.look.colour.api.Colour
import dev.hivens.ui.theme.ThemedContextMenu

/**
 * What text a person edits or selects is drawn with, from the axes where it is drawn: the selection and its handles in
 * the lead over the page, and the right-click menu as the kit's own.
 */
@Composable
internal fun TextInputLook(content: @Composable () -> Unit) {
    val answers = Colour.local.current
    val selection = remember(answers) { TextSelectionColors(handleColor = answers.paintLead, backgroundColor = answers.fillSelection(answers.groundPage)) }
    CompositionLocalProvider(LocalTextSelectionColors provides selection) { ThemedContextMenu(content) }
}

/** Text that can be selected and copied, a code to read off say, drawn the way the kit's fields draw a selection. */
@Composable
fun NxSelectable(content: @Composable () -> Unit) {
    TextInputLook { SelectionContainer(content = content) }
}
