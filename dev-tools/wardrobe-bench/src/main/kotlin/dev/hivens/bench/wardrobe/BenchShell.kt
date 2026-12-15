@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.bench.wardrobe

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private val PLACES = listOf("home" to "home", "packs" to "deployed_code", "browse" to "explore", "wardrobe" to "checkroom", "settings" to "settings")

/** The places that are drawn. The rest of the rail is there for the measure of it and leads nowhere. */
private val DRAWN = setOf("browse", "wardrobe")

/** The rail, the page it leads to, and over every page the corner with who is playing. */
@Composable
fun BenchShell(start: String) {
    val looks = rememberLooks()
    var place by remember { mutableStateOf(start.takeIf { it in DRAWN } ?: "wardrobe") }
    val face = looks?.run { wornSkin ?: skins.firstOrNull() }
    var profile by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxSize()) {
            WideNavigationRail(Modifier.fillMaxHeight()) {
                PLACES.forEach { (to, icon) ->
                    val here = to == place
                    WideNavigationRailItem(
                        selected = here, onClick = { if (to in DRAWN) place = to }, enabled = to in DRAWN,
                        icon = { Icon(icon, fill = here) }, label = { Text(Words["nav.$to"]) }, railExpanded = false,
                    )
                }
            }
            val page = Modifier.weight(1f).fillMaxHeight().padding(top = 20.dp, end = 20.dp, bottom = 20.dp)
            if (place == "browse") BrowseScreen(page) else if (looks != null && looks.skins.isNotEmpty()) WardrobeScreen(looks, page) else Waiting(page)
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
                if (face != null) Face(face, Modifier.fillMaxSize().padding(top = 8.dp))
            }
        }
        ProfileCard(profile, face, onDismiss = { profile = false }, Modifier.align(Alignment.TopEnd))
    }
}

private val CORNER = 60.dp

@Composable
private fun Waiting(modifier: Modifier) = Box(modifier, contentAlignment = Alignment.Center) { LoadingIndicator(Modifier.size(64.dp)) }

/** What the page is called, leaving the room the corner over it takes. */
@Composable
fun PageTitle(text: String) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, end = 136.dp).heightIn(min = CORNER), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.displaySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}
