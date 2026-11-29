package hivens.ui.nx

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import hivens.look.colour.api.Colour
import hivens.look.colour.api.LocalInk
import hivens.look.feedback.api.Feedback
import hivens.look.feedback.api.FeedbackTarget
import hivens.ui.press.clickable
import hivens.ui.theme.NxColor
import hivens.ui.theme.NxShapes

/**
 * The one action a page floats over its content, a square of the lead raised off the page: what it holds draws in the
 * ink that reads on [color].
 */
@Composable
fun NxFab(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = NxColor.lead(),
    content: @Composable () -> Unit,
) {
    val shape = NxShapes.sheet
    val interaction = remember { MutableInteractionSource() }
    Box(
        modifier = modifier
            .size(FAB)
            .shadow(6.dp, shape)
            .clip(shape)
            .background(color)
            .clickable(interaction, Feedback.indication(FeedbackTarget.Control), role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalInk provides Colour.local.current.inkOn(color), content = content)
    }
}

private val FAB = 56.dp
