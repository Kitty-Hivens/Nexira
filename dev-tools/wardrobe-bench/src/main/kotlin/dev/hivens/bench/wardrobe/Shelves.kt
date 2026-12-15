@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.bench.wardrobe

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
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

/** The skins to dress in, as many side by side as the room takes, with what is above them. */
@Composable
fun Shelves(looks: List<Look>, shown: Look, worn: Look, onShow: (Look) -> Unit, onProfile: () -> Unit, modifier: Modifier) {
    var capes by remember { mutableStateOf(false) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(Words["title"], Modifier.weight(1f), style = MaterialTheme.typography.displaySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val light = LocalLight.current
            FilledTonalIconButton(onClick = { light.value = !light.value }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(52.dp)) {
                Icon(if (light.value) "dark_mode" else "light_mode")
            }
            Surface(onClick = onProfile, shape = MaterialShapes.Cookie9Sided.toShape(), color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(60.dp)) {
                Face(worn, Modifier.fillMaxSize().padding(top = 8.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                listOf(false to "tab.skins", true to "tab.capes").forEach { (tab, word) ->
                    ToggleButton(
                        checked = capes == tab, onCheckedChange = { capes = tab }, modifier = Modifier.heightIn(min = 52.dp),
                        shapes = if (tab) ButtonGroupDefaults.connectedTrailingButtonShapes() else ButtonGroupDefaults.connectedLeadingButtonShapes(),
                    ) {
                        Icon(if (tab) "flag" else "apparel", 22.dp, fill = capes == tab)
                        Text(Words[word], Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
                    }
                }
            }
            Spacer(Modifier.weight(1f))
            FilledTonalButton(onClick = {}, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 52.dp)) {
                Icon("add", 22.dp)
                Text(Words["add"], Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
        if (capes) NoCapes(Modifier.fillMaxWidth().weight(1f))
        else LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 208.dp),
            modifier = Modifier.weight(1f).clip(MaterialTheme.shapes.extraLarge),
            contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val (own, standard) = looks.partition { it.own }
            shelf("own", own, shown, worn, onShow)
            shelf("standard", standard, shown, worn, onShow)
        }
    }
}

private fun LazyGridScope.shelf(word: String, looks: List<Look>, shown: Look, worn: Look, onShow: (Look) -> Unit) {
    if (looks.isEmpty()) return
    item(key = "shelf:$word", span = { GridItemSpan(maxLineSpan) }) {
        Row(Modifier.padding(top = 8.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Words[word], style = MaterialTheme.typography.titleLarge)
            Text("${looks.size}", Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
    items(looks, key = { it.id }) { look -> LookCard(look, shown == look, worn == look) { onShow(look) } }
}

/** A skin on its shelf. Under the pointer it waves, pressed it goes to the stage, and its corners say which one is there. */
@Composable
private fun LookCard(look: Look, shown: Boolean, worn: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val touch = remember { MutableInteractionSource() }
    val hovered by touch.collectIsHoveredAsState()
    val corner by animateDpAsState(if (shown) 72.dp else if (hovered) 40.dp else 28.dp, motion.fastSpatialSpec())
    val grown by animateFloatAsState(if (hovered || shown) 1.07f else 1f, motion.defaultSpatialSpec())
    val ground by animateColorAsState(if (shown) scheme.primaryContainer else if (hovered) scheme.surfaceContainerHighest else scheme.surfaceContainer, motion.defaultEffectsSpec())
    val ink by animateColorAsState(if (shown) scheme.onPrimaryContainer else scheme.onSurface, motion.defaultEffectsSpec())
    val state = remember { SkinViewState(initialYaw = 0.42f, initialPitch = 0.06f, initialAnimation = Pose.IDENTITY.asSource()) }
    var greeted by remember { mutableStateOf(false) }
    LaunchedEffect(hovered) {
        if (hovered) state.play(layered(Poses.Wave.asSource(), Cycles.handWave())) else if (greeted) state.play(Pose.IDENTITY.asSource())
        greeted = greeted || hovered
    }
    Surface(onClick = onClick, shape = RoundedCornerShape(corner), color = ground, interactionSource = touch, modifier = Modifier.aspectRatio(0.8f)) {
        Box(Modifier.fillMaxSize()) {
            SkinView3D(
                look.skin, Modifier.fillMaxSize().padding(top = 18.dp, bottom = 66.dp).scale(grown),
                interactive = false, autoSpin = false, framing = SkinFraming.Bust, state = state, rim = if (shown) scheme.primary else scheme.outline,
            )
            Column(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(ground).padding(start = 18.dp, end = 18.dp, top = 8.dp, bottom = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(look.name, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    Words[if (look.slim) "arms.slim" else "arms.classic"], style = MaterialTheme.typography.bodyMedium,
                    color = if (shown) ink.copy(alpha = 0.8f) else scheme.onSurfaceVariant, maxLines = 1,
                )
            }
            if (worn) Surface(
                shape = MaterialShapes.Cookie9Sided.toShape(), color = scheme.primary, contentColor = scheme.onPrimary,
                modifier = Modifier.align(Alignment.TopEnd).padding(14.dp).size(38.dp),
            ) { Box(contentAlignment = Alignment.Center) { Icon("check", 22.dp) } }
        }
    }
}

/** Only the head of a skin, for where a face says who this is. */
@Composable
fun Face(look: Look, modifier: Modifier) {
    Box(modifier) {
        SkinView3D(
            look.skin, Modifier.fillMaxSize(), interactive = false, autoSpin = false, framing = SkinFraming.Bust,
            state = remember { SkinViewState(initialYaw = 0.35f, initialPitch = 0.05f) }, rim = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun NoCapes(modifier: Modifier) {
    Box(modifier.clip(MaterialTheme.shapes.extraLarge).background(MaterialTheme.colorScheme.surfaceContainerLow), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(32.dp)) {
            Surface(shape = MaterialShapes.Clover4Leaf.toShape(), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(148.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon("flag", 64.dp) }
            }
            Text(Words["capes.none"], style = MaterialTheme.typography.headlineSmall)
            Text(Words["capes.line"], style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}
