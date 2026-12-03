package dev.hivens.ui.press

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.text.TextStyle
import dev.hivens.look.colour.api.LocalInk
import dev.hivens.ui.nx.LocalNxTextStyle
import dev.hivens.ui.nx.currentTextStyle
import dev.hivens.ui.theme.NxType
import androidx.compose.material3.ButtonElevation
import androidx.compose.material3.IconButtonColors
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.IconButton as MaterialIconButton
import androidx.compose.material3.OutlinedButton as MaterialOutlinedButton
import androidx.compose.material3.TextButton as MaterialTextButton

// Material's buttons under the pointer the look has for a press, see Press.kt. A pointer the caller's own
// modifier asks for, a link's say, wins over it. Their colours are the kit's from the colour axis
// (NxButtonDefaults), and what stands in them is drawn in the ink and the label role the button gives it,
// so nothing of a Material theme is read.

/**
 * What a Material button holds, in the kit's ink and text style: the colour the button gives its content, and the label
 * role, or no change of style where [textStyle] is null.
 */
@Composable
private fun KitContent(textStyle: TextStyle? = NxType.labelLarge, content: @Composable () -> Unit) {
    val ink = LocalContentColor.current
    if (textStyle == null) {
        CompositionLocalProvider(LocalInk provides ink, content = content)
    } else {
        CompositionLocalProvider(LocalInk provides ink, LocalNxTextStyle provides currentTextStyle.merge(textStyle), content = content)
    }
}

/** Material's Button, with the look's pointer. */
@Composable
fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.shape,
    colors: ButtonColors = NxButtonDefaults.buttonColors(),
    elevation: ButtonElevation? = ButtonDefaults.buttonElevation(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = MaterialButton(onClick, Modifier.pressCursor(enabled).then(modifier), enabled, shape, colors, elevation, border, contentPadding, interactionSource) { KitContent { content() } }

/** Material's OutlinedButton, with the look's pointer. */
@Composable
fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.outlinedShape,
    colors: ButtonColors = NxButtonDefaults.outlinedButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = NxButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = MaterialOutlinedButton(onClick, Modifier.pressCursor(enabled).then(modifier), enabled, shape, colors, elevation, border, contentPadding, interactionSource) { KitContent { content() } }

/** Material's TextButton, with the look's pointer. */
@Composable
fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shape: Shape = ButtonDefaults.textShape,
    colors: ButtonColors = NxButtonDefaults.textButtonColors(),
    elevation: ButtonElevation? = null,
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    interactionSource: MutableInteractionSource? = null,
    content: @Composable RowScope.() -> Unit,
) = MaterialTextButton(onClick, Modifier.pressCursor(enabled).then(modifier), enabled, shape, colors, elevation, border, contentPadding, interactionSource) { KitContent { content() } }

/** Material's IconButton, with the look's pointer. */
@Composable
fun IconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: IconButtonColors = NxButtonDefaults.iconButtonColors(),
    interactionSource: MutableInteractionSource? = null,
    content: @Composable () -> Unit,
) = MaterialIconButton(onClick = onClick, modifier = Modifier.pressCursor(enabled).then(modifier), enabled = enabled, colors = colors, interactionSource = interactionSource) { KitContent(textStyle = null, content = content) }
