package dev.hivens.wardrobe.page

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import dev.hivens.ui.cursor.dragCursor
import dev.hivens.ui.skin3d.SkinFraming
import dev.hivens.ui.skin3d.SkinView3D
import dev.hivens.ui.skin3d.SkinViewState
import dev.hivens.ui.skin3d.rememberSkinViewState
import dev.hivens.ui.theme.Motion
import dev.hivens.ui.theme.NxColor

/** The figure as this look draws it: the theme's lead along its edge, still where the look holds drift still, and the look's pointer over it. */
@Composable
internal fun NxSkinView(
    skin: ImageBitmap,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    autoSpin: Boolean = true,
    framing: SkinFraming = SkinFraming.Full,
    cape: ImageBitmap? = null,
    state: SkinViewState = rememberSkinViewState(),
    kept: Boolean = false,
) = SkinView3D(
    skin,
    rim = NxColor.lead(),
    moves = Motion.drift != null,
    modifier = if (interactive) modifier.dragCursor(state.dragging) else modifier,
    interactive = interactive,
    autoSpin = autoSpin,
    framing = framing,
    cape = cape,
    state = state,
    kept = kept,
)
