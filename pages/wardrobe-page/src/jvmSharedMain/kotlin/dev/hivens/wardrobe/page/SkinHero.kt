package dev.hivens.wardrobe.page

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.skin3d.SkinFraming
import dev.hivens.ui.skin3d.SkinView3D
import dev.hivens.ui.skin3d.SkinViewState
import dev.hivens.ui.skin3d.rememberSkinViewState
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.wardrobe.page.skins.SkinManager

/**
 * Live 3D skin for [playerName], loaded through [skins]. Loads the raw texture off the IO dispatcher
 * and re-loads when [refreshKey] changes (the uploader bumps it after an upload
 * or a manual refresh). Shows a spinner until the first texture arrives.
 *
 * Public for the profile page, which shows the player's skin through the skins this module keeps.
 */
@Composable
fun SkinHero(
    skins: SkinManager,
    playerName: String,
    refreshKey: Int,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    autoSpin: Boolean = true,
    framing: SkinFraming = SkinFraming.Full,
    cape: ImageBitmap? = null,
    state: SkinViewState = rememberSkinViewState(),
) {
    var skin by remember(playerName) { mutableStateOf<ImageBitmap?>(null) }
    // Null alone cannot say which of the two states this is. It meant both "still
    // fetching" and "there is nothing to fetch", so a player with no skin on file,
    // or no network, got a spinner that never stopped.
    var resolved by remember(playerName) { mutableStateOf(false) }

    LaunchedEffect(playerName, refreshKey) {
        resolved = false
        // finally: a decode that throws -- a corrupt cached PNG reaches
        // toComposeImageBitmap -- would otherwise leave the spinner running for
        // good, which is the state this flag was added to end.
        try {
            skin = skins.getRawSkin(playerName)
        } finally {
            resolved = true
        }
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        val current = skin
        if (current != null) {
            SkinView3D(
                current,
                Modifier.fillMaxSize(),
                interactive = interactive,
                autoSpin = autoSpin,
                framing = framing,
                cape = cape,
                state = state,
            )
        } else if (!resolved) {
            NxSpinner(
                color = NxColor.lead(),
                strokeWidth = 2.dp,
                modifier = Modifier.size(28.dp),
            )
        } else {
            Symbol(NxIcon.Person, null, tint = NxInk.quiet, size = 48.dp)
        }
    }
}
