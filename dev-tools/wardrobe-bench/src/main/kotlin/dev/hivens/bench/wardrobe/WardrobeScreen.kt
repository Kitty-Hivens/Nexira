@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.bench.wardrobe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

private val PLACES = listOf("home" to "home", "packs" to "deployed_code", "browse" to "explore", "wardrobe" to "checkroom", "settings" to "settings")

/** How long a made-up server takes to dress the player. */
private const val DRESSING_MS = 1100L

/**
 * The wardrobe: a stage with the figure in full height, and beside it the shelves it is dressed from.
 *
 * A press on a shelf puts the skin on the figure and nothing else. Wearing it, which is what reaches the server, is the
 * one large button on the stage, so looking through the shelves changes nothing for anybody.
 */
@Composable
fun WardrobeScreen(looks: List<Look>, openProfile: Boolean = false) {
    if (looks.isEmpty()) return
    var worn by remember { mutableStateOf(looks.first()) }
    var shown by remember { mutableStateOf(looks.first()) }
    var dressing by remember { mutableStateOf<Look?>(null) }
    var profile by remember { mutableStateOf(openProfile) }

    LaunchedEffect(dressing) {
        val next = dressing ?: return@LaunchedEffect
        delay(DRESSING_MS)
        worn = next
        dressing = null
    }

    val stage: @Composable (Modifier) -> Unit = { m ->
        Stage(shown, looks.indexOf(shown), worn = shown == worn, dressing = dressing != null, onWear = { dressing = shown }, m)
    }
    val shelves: @Composable (Modifier) -> Unit = { m ->
        Shelves(looks, shown, worn, onShow = { shown = it }, onProfile = { profile = !profile }, modifier = m)
    }

    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            WideNavigationRail(Modifier.fillMaxHeight()) {
                PLACES.forEach { (place, icon) ->
                    val here = place == "wardrobe"
                    WideNavigationRailItem(selected = here, onClick = {}, icon = { Icon(icon, fill = here) }, label = { Text(Words["nav.$place"]) }, railExpanded = false)
                }
            }
            BoxWithConstraints(Modifier.weight(1f).fillMaxHeight().padding(top = 20.dp, end = 20.dp, bottom = 20.dp)) {
                if (maxWidth < STACKED_BELOW) {
                    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        stage(Modifier.fillMaxWidth().height(this@BoxWithConstraints.maxHeight * 0.52f))
                        shelves(Modifier.fillMaxWidth().weight(1f))
                    }
                } else {
                    // The stage is as wide as a figure of this height wants, and the shelves have the rest: on a wide
                    // window more skins stand side by side, and nothing is stretched to reach an edge.
                    val stageWidth = (maxHeight * 0.74f).coerceIn(360.dp, maxWidth * 0.46f)
                    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                        stage(Modifier.width(stageWidth).fillMaxHeight())
                        shelves(Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
        }
        ProfileCard(profile, worn, onDismiss = { profile = false }, Modifier.align(Alignment.TopEnd))
    }
}

private val STACKED_BELOW = 860.dp
