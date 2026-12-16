@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.ui.skin3d.Cycles
import dev.hivens.ui.skin3d.Pose
import dev.hivens.ui.skin3d.Poses
import dev.hivens.ui.skin3d.SkinFraming
import dev.hivens.ui.skin3d.SkinView3D
import dev.hivens.ui.skin3d.SkinViewState
import dev.hivens.ui.skin3d.asSource
import dev.hivens.ui.skin3d.layered
import dev.hivens.wardrobe.api.CapeStanding

/** The skins to dress in, as many side by side as the room takes, with what is above them. */
@Composable
fun Shelves(
    looks: Looks, capes: Boolean, skin: Look, cape: Look?,
    onTab: (Boolean) -> Unit, onSkin: (Look) -> Unit, onCape: (Look) -> Unit, onAdd: () -> Unit, modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        PageTitle(Words["title"])
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                listOf(false to "tab.skins", true to "tab.capes").forEach { (tab, word) ->
                    ToggleButton(
                        checked = capes == tab, onCheckedChange = { onTab(tab) }, modifier = Modifier.heightIn(min = 52.dp),
                        shapes = if (tab) ButtonGroupDefaults.connectedTrailingButtonShapes() else ButtonGroupDefaults.connectedLeadingButtonShapes(),
                    ) {
                        Icon(if (tab) "flag" else "apparel", 22.dp, fill = capes == tab)
                        Text(Words[word], Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            if (!capes || looks.capeStanding != CapeStanding.Given) FilledTonalButton(onClick = onAdd, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 52.dp)) {
                Icon("add", 22.dp)
                Text(Words["add"], Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
        if (capes && looks.capes.isEmpty()) NoCapes(looks.capeStanding, Modifier.fillMaxWidth().weight(1f))
        else LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 208.dp),
            modifier = Modifier.weight(1f).clip(MaterialTheme.shapes.extraLarge),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (capes) shelf("own", looks.capes) { CapeCard(it, skin, shown = it.id == cape?.id, worn = it.id == looks.wornCape?.id) { onCape(it) } }
            else listOf("own" to looks.own, "standard" to looks.standard).forEach { (word, shelf) ->
                shelf(word, shelf) { LookCard(it, shown = it.id == skin.id, worn = it.id == looks.wornSkin?.id) { onSkin(it) } }
            }
        }
    }
}

private fun LazyGridScope.shelf(word: String, looks: List<Look>, card: @Composable (Look) -> Unit) {
    if (looks.isEmpty()) return
    item(key = "shelf:$word", span = { GridItemSpan(maxLineSpan) }) {
        Row(Modifier.padding(top = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Words[word], style = MaterialTheme.typography.titleLarge)
            Text("${looks.size}", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    items(looks, key = { it.id }) { card(it) }
}

/** A skin on its shelf. Under the pointer it waves, pressed it goes to the stage. */
@Composable
private fun LookCard(look: Look, shown: Boolean, worn: Boolean, onClick: () -> Unit) {
    val state = remember { SkinViewState(initialYaw = 0.42f, initialPitch = 0.06f, initialAnimation = Pose.IDENTITY.asSource()) }
    Card(look.name, Words[if (look.slim) "arms.slim" else "arms.classic"], shown, worn, onClick) { hovered, rim, m ->
        var greeted by remember { mutableStateOf(false) }
        LaunchedEffect(hovered) {
            if (hovered) state.play(layered(Poses.Wave.asSource(), Cycles.handWave())) else if (greeted) state.play(Pose.IDENTITY.asSource())
            greeted = greeted || hovered
        }
        SkinView3D(look.picture, rim, moves = true, m, interactive = false, autoSpin = false, framing = SkinFraming.Bust, state = state, kept = !shown)
    }
}

/** A cape on its shelf, on the back of the skin the stage shows, which turns a little towards whoever points at it. */
@Composable
private fun CapeCard(cape: Look, on: Look, shown: Boolean, worn: Boolean, onClick: () -> Unit) {
    val state = remember { SkinViewState(initialYaw = BEHIND, initialPitch = 0.06f, initialAnimation = Pose.IDENTITY.asSource()) }
    Card(cape.name, null, shown, worn, onClick) { hovered, rim, m ->
        val yaw by animateFloatAsState(if (hovered) BEHIND + 0.5f else BEHIND, MaterialTheme.motionScheme.defaultSpatialSpec())
        SideEffect { state.yaw = yaw }
        SkinView3D(on.picture, rim, moves = true, m, interactive = false, autoSpin = false, framing = SkinFraming.Bust, cape = cape.picture, state = state, kept = !shown)
    }
}

/** A look on its shelf: the figure [figure] draws, what it is called, and corners and a mark that say which one is on the stage and which is worn. */
@Composable
private fun Card(name: String, line: String?, shown: Boolean, worn: Boolean, onClick: () -> Unit, figure: @Composable (hovered: Boolean, rim: Color, Modifier) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val touch = remember { MutableInteractionSource() }
    val hovered by touch.collectIsHoveredAsState()
    val corner by animateDpAsState(if (shown) 72.dp else if (hovered) 40.dp else 28.dp, motion.fastSpatialSpec())
    val grown by animateFloatAsState(if (hovered || shown) 1.07f else 1f, motion.defaultSpatialSpec())
    val ground by animateInScheme(if (shown) scheme.primaryContainer else if (hovered) scheme.surfaceContainerHighest else scheme.surfaceContainer, motion.defaultEffectsSpec())
    val ink by animateInScheme(if (shown) scheme.onPrimaryContainer else scheme.onSurface, motion.defaultEffectsSpec())
    Surface(onClick = onClick, shape = RoundedCornerShape(corner), color = ground, interactionSource = touch, modifier = Modifier.aspectRatio(0.8f)) {
        Box(Modifier.fillMaxSize()) {
            figure(hovered, if (shown) scheme.primary else scheme.outline, Modifier.fillMaxSize().padding(top = 18.dp, bottom = 66.dp).scale(grown))
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(ground).padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(name, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(line.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = if (shown) ink.copy(alpha = 0.8f) else scheme.onSurfaceVariant, maxLines = 1)
            }
            if (worn) Surface(
                shape = MaterialShapes.Cookie9Sided.toShape(), color = scheme.primary, contentColor = scheme.onPrimary,
                modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).size(38.dp),
            ) { Box(contentAlignment = Alignment.Center) { Icon("check", 22.dp) } }
        }
    }
}

private const val BEHIND = 3.6f

/** Only the head of a skin, for where a face says who this is. */
@Composable
fun Face(skin: ImageBitmap, modifier: Modifier) {
    Box(modifier) {
        SkinView3D(
            skin, MaterialTheme.colorScheme.primary, moves = true, Modifier.fillMaxSize(), interactive = false, autoSpin = false, framing = SkinFraming.Bust,
            state = remember { SkinViewState(initialYaw = 0.35f, initialPitch = 0.05f) }, kept = true,
        )
    }
}

@Composable
private fun NoCapes(standing: CapeStanding, modifier: Modifier) {
    Box(modifier.clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainerLow), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(32.dp)) {
            Surface(shape = MaterialShapes.Clover4Leaf.toShape(), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(148.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon("flag", 64.dp) }
            }
            Text(Words["capes.none"], style = MaterialTheme.typography.headlineSmall)
            Text(Words[when (standing) { CapeStanding.Refused -> "capes.line"; CapeStanding.Given -> "capes.given"; else -> "capes.free" }], style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}
