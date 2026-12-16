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
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.decodeRaster
import dev.hivens.ui.skin3d.SkinFraming
import dev.hivens.ui.skin3d.SkinViewState
import dev.hivens.ui.skin3d.rememberSkinViewState
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.NxInk
import dev.hivens.wardrobe.api.AskPlayer
import dev.hivens.wardrobe.api.PlayerRef
import dev.hivens.wardrobe.api.PlayerSkinView
import dev.hivens.wardrobe.api.WardrobeKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The skin of [player] in 3D, asked of the wardrobe and drawn anew whenever it changes there. A spinner
 * stands in until the answer is known, and a silhouette where there is no skin to show.
 *
 * Public for the profile page, which shows the player's skin the same way.
 */
@Composable
fun SkinHero(
    player: PlayerRef,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
    autoSpin: Boolean = true,
    framing: SkinFraming = SkinFraming.Full,
    cape: ImageBitmap? = null,
    state: SkinViewState = rememberSkinViewState(),
) {
    val ask = rememberScopedCommand(WardrobeKeys.AskPlayer)
    val found = rememberScopedSource(WardrobeKeys.Players).valueOrNull()?.get(player.key)
    var read by remember(player) { mutableStateOf<Pair<PlayerSkinView, ImageBitmap?>?>(null) }
    LaunchedEffect(player, ask == null) { ask?.invoke(AskPlayer(player)) }
    LaunchedEffect(player, found) {
        if (found != null && found.status != PlayerSkinView.Status.Looking) read = found to found.texture?.let { readPicture(it) }
    }

    Box(modifier, contentAlignment = Alignment.Center) {
        val skin = read?.second
        if (skin != null) {
            NxSkinView(
                skin,
                Modifier.fillMaxSize(),
                interactive = interactive,
                autoSpin = autoSpin,
                framing = framing,
                cape = cape,
                state = state,
            )
        } else if (ask != null && read == null) {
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

/** The picture at [path], or null where it cannot be read as one. */
internal suspend fun readPicture(path: String): ImageBitmap? = withContext(Dispatchers.IO) {
    runCatching { decodeRaster(File(path).readBytes())?.use { it.toImageBitmap() } }.getOrNull()
}
