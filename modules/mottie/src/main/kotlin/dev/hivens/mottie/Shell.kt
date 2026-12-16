@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.WideNavigationRail
import androidx.compose.material3.WideNavigationRailItem
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.launch.JavaRuntimes
import kotlinx.coroutines.delay
import java.nio.file.Path
import kotlin.time.Duration.Companion.milliseconds

private val PLACES = listOf("home" to "home", "packs" to "deployed_code", "browse" to "explore", "wardrobe" to "checkroom")

/** The places that are drawn. The rest of the rail is there for the measure of it and leads nowhere. */
private val DRAWN = setOf("browse", "wardrobe")

/** The rail, the page it leads to, and over every page the corner with who is playing. */
@Composable
fun Shell(start: String, kept: Kept, shared: ISettingsService, runtimes: JavaRuntimes, data: Path) {
    val looks = rememberLooks()
    var place by remember { mutableStateOf(start.takeIf { it in DRAWN } ?: "wardrobe") }
    val drawn = followed(place)
    val players = rememberPlayers(looks)
    var profile by remember { mutableStateOf(false) }
    val desk = LocalDesk.current
    var leaving by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val javas = remember(runtimes) { Javas(runtimes, scope) }
    val games = remember(shared) { Games(shared, scope) }
    Box(Modifier.fillMaxSize().letsGoOfTyping()) {
        Row(Modifier.fillMaxSize()) {
            Rail(place, leaving, onLeave = { leaving = true; settings = false }.takeIf { desk != null }, settings, onSettings = { settings = !settings }) { place = it; settings = false; kept.leftOn(it) }
            val page = Modifier.weight(1f).fillMaxHeight().padding(top = 20.dp, end = 20.dp, bottom = 20.dp)
            if (drawn == "browse") BrowseScreen(page) else if (looks == null) Waiting(page) else if (looks.fallback != null) WardrobeScreen(looks, page) else NoSkins(page)
        }
        Row(
            Modifier.align(Alignment.TopEnd).padding(top = 28.dp, end = 20.dp).heightIn(min = CORNER),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
        ) {
            val light = LocalLight.current
            FilledTonalIconButton(onClick = { light.value = !light.value }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(52.dp)) {
                Icon(if (light.value) "dark_mode" else "light_mode")
            }
            Surface(onClick = { profile = !profile }, shape = MaterialShapes.Cookie9Sided.toShape(), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(CORNER)) {
                Portrait(players.face(players.playing), Modifier.padding(top = 8.dp), 30.dp)
            }
        }
        ProfileCard(profile, players, onDismiss = { profile = false }, Modifier.align(Alignment.TopEnd))
        SettingsPanel(settings, kept, games, javas, data, onDismiss = { settings = false }, Modifier.align(Alignment.BottomStart))
        LeaveCard(leaving, onLeave = { desk?.quit() }, onStay = { leaving = false }, Modifier.align(Alignment.BottomStart))
    }
}

/**
 * The page to draw for [place]. One nobody has been to yet comes once the rail has moved: composing it for the first time
 * holds the thread that draws for a third of a second, and a press nothing answers reads as one that missed.
 */
@Composable
private fun followed(place: String): String {
    val been = remember { mutableSetOf(place) }
    var drawn by remember { mutableStateOf(place) }
    LaunchedEffect(place) {
        if (place !in been) delay(RAIL_MOVES)
        been += place
        drawn = place
    }
    return if (place in been) place else drawn
}

private val RAIL_MOVES = 80.milliseconds

/** The places at the top, and at the bottom what is about Mottie itself: its settings and the way out. */
@Composable
internal fun Rail(place: String, leaving: Boolean, onLeave: (() -> Unit)?, settings: Boolean = false, onSettings: () -> Unit = {}, onPlace: (String) -> Unit) = key(MaterialTheme.colorScheme) {
    Box {
        WideNavigationRail(Modifier.fillMaxHeight()) {
            PLACES.forEach { (to, icon) -> Place(Words["nav.$to"], icon, selected = to == place, enabled = to in DRAWN) { onPlace(to) } }
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Place(Words["nav.settings"], "settings", selected = settings, enabled = true, onClick = onSettings)
            Place(Words["nav.leave"], "logout", selected = leaving, enabled = onLeave != null) { onLeave?.invoke() }
        }
    }
}

@Composable
private fun Place(name: String, icon: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) = WideNavigationRailItem(
    selected = selected, onClick = onClick, enabled = enabled, icon = { Icon(icon, fill = selected) }, label = { Text(name) }, railExpanded = false,
)

private val CORNER = 60.dp

/** The face of a player, or the sign of one where nobody knows what they look like. */
@Composable
fun Portrait(skin: ImageBitmap?, inset: Modifier, sign: Dp) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    if (skin != null) Face(skin, Modifier.fillMaxSize().then(inset)) else Icon("person", sign)
}

/** No skin of the person's own, no client to read the game's out of, and no network to fetch them over. */
@Composable
private fun NoSkins(modifier: Modifier) = Sign("checkroom", Words["skins.none"], Words["skins.none.line"], modifier) {}

@Composable
private fun Waiting(modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(64.dp)) }

/** What the page is called, leaving the room the corner over it takes. */
@Composable
fun PageTitle(text: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 136.dp).heightIn(min = CORNER), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.displaySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
