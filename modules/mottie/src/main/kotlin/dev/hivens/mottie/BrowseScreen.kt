@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

private class Pack(val name: String, word: String, val loader: String, val version: String, val theme: String, val loads: Int, val year: Int, val server: Boolean) {
    val line: String = Words["pack.$word"]
}

private val PACKS = listOf(
    Pack("Create: Above", "create-above", "Forge", "1.20.1", "tech", 4_100, 2025, true),
    Pack("Industrial Age", "industrial-age", "Forge", "1.12.2", "tech", 2_700, 2023, true),
    Pack("Arcane Roads", "arcane-roads", "NeoForge", "1.21.1", "magic", 1_900, 2026, false),
    Pack("Skylands", "skylands", "Fabric", "1.21.1", "survival", 3_300, 2025, true),
    Pack("Featherlight", "featherlight", "Fabric", "1.21.11", "fast", 9_800, 2026, false),
    Pack("Deep Below", "deep-below", "NeoForge", "1.21.1", "adventure", 1_200, 2026, true),
    Pack("Old Workshop", "old-workshop", "Forge", "1.7.10", "tech", 5_600, 2021, true),
    Pack("Moonbloom", "moonbloom", "Forge", "1.20.1", "magic", 2_200, 2024, false),
    Pack("Hard Winter", "hard-winter", "Fabric", "1.20.1", "survival", 1_700, 2024, true),
    Pack("Far Horizons", "far-horizons", "NeoForge", "1.21.1", "adventure", 2_900, 2026, true),
    Pack("Quick Start", "quick-start", "Quilt", "1.20.1", "fast", 3_900, 2024, false),
    Pack("Runesmith", "runesmith", "Forge", "1.12.2", "magic", 1_400, 2022, true),
)

private val THEMES = listOf("tech" to "settings_suggest", "magic" to "auto_fix_high", "adventure" to "explore", "fast" to "speed", "survival" to "local_fire_department")
private val SHAPES = listOf(MaterialShapes.Cookie6Sided, MaterialShapes.Clover4Leaf, MaterialShapes.Sunny, MaterialShapes.Gem, MaterialShapes.Cookie9Sided, MaterialShapes.Puffy)
private const val VERSIONS_AT_FIRST = 4

/** What is being looked for. One holder, so the panel, the chips over the results and the results read the same thing. */
private class Wanted {
    var text by mutableStateOf("")
    val loaders = mutableStateListOf<String>()
    val versions = mutableStateListOf<String>()
    val themes = mutableStateListOf<String>()
    var server by mutableStateOf(false)
    var sort by mutableStateOf("popular")

    val count: Int get() = loaders.size + versions.size + themes.size + if (server) 1 else 0

    fun reset() {
        loaders.clear(); versions.clear(); themes.clear(); server = false
    }

    fun found(): List<Pack> = PACKS.filter { p ->
        (text.isBlank() || p.name.contains(text, true) || p.line.contains(text, true)) &&
            (loaders.isEmpty() || p.loader in loaders) && (versions.isEmpty() || p.version in versions) &&
            (themes.isEmpty() || p.theme in themes) && (!server || p.server)
    }.sortedWith(
        when (sort) {
            "new" -> compareByDescending<Pack> { it.year }.thenByDescending { it.loads }
            "name" -> compareBy { it.name }
            else -> compareByDescending { it.loads }
        },
    )
}

/**
 * The catalogue. Where the wardrobe has its stage this has the filters, in the same place and the same plane: a page
 * is one large thing on the left and what it works on beside it. What is chosen also stands over the results, where
 * it is taken off again, so the panel may be put away. On a window with no room for it, it is.
 */
@Composable
fun BrowseScreen(modifier: Modifier) {
    val wanted = remember { Wanted() }
    BoxWithConstraints(modifier) {
        val roomy = maxWidth >= PANEL_FROM
        var open by remember(roomy) { mutableStateOf(roomy) }
        Row(Modifier.fillMaxSize()) {
            AnimatedVisibility(
                open,
                enter = expandHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeIn(),
                exit = shrinkHorizontally(MaterialTheme.motionScheme.defaultSpatialSpec()) + fadeOut(),
            ) { Filters(wanted, Modifier.padding(end = 32.dp).width(360.dp).fillMaxHeight()) }
            Results(wanted, open, onFilters = { open = !open }, Modifier.weight(1f).fillMaxHeight())
        }
    }
}

private val PANEL_FROM = 1040.dp

@Composable
private fun Filters(wanted: Wanted, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier.clip(MaterialTheme.shapes.extraLarge).background(scheme.surfaceContainerLow).verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(28.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Words["filters"], Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            AnimatedVisibility(wanted.count > 0, enter = fadeIn(), exit = fadeOut()) {
                TextButton(onClick = wanted::reset, shapes = ButtonDefaults.shapes()) { Text(Words["filters.reset"]) }
            }
        }
        Group("filter.loader") {
            // Four and never many, so all of them stand in sight, each as wide as its half.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Fabric", "Forge", "NeoForge", "Quilt").chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        pair.forEach { loader -> Choice(loader, loader in wanted.loaders, Modifier.weight(1f)) { wanted.loaders.flip(loader) } }
                    }
                }
            }
        }
        Group("filter.version") {
            // Versions are endless, so the ones most played are in sight and the rest are one press away.
            var all by remember { mutableStateOf(false) }
            val versions = PACKS.groupBy { it.version }.entries.sortedByDescending { it.value.size }.map { it.key }
            FlowRow(Modifier.animateContentSize(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (if (all) versions else versions.take(VERSIONS_AT_FIRST)).forEach { v -> Choice(v, v in wanted.versions) { wanted.versions.flip(v) } }
                if (!all && versions.size > VERSIONS_AT_FIRST) TextButton(onClick = { all = true }, shapes = ButtonDefaults.shapes(), modifier = Modifier.height(48.dp)) { Text(Words["filter.more"]) }
            }
        }
        Group("filter.theme") {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                THEMES.forEach { (theme, icon) -> Choice(Words["theme.$theme"], theme in wanted.themes, icon = icon) { wanted.themes.flip(theme) } }
            }
        }
        Surface(onClick = { wanted.server = !wanted.server }, shape = RoundedCornerShape(24.dp), color = scheme.surfaceContainerHighest) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(Words["filter.server"], style = MaterialTheme.typography.titleMedium)
                    Text(Words["filter.server.line"], style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                Switch(checked = wanted.server, onCheckedChange = { wanted.server = it })
            }
        }
    }
}

private fun MutableList<String>.flip(value: String) {
    if (!remove(value)) add(value)
}

@Composable
private fun Group(word: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(Words[word], style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** One thing that may be chosen beside others. Round it is not chosen, and squarer it is, so colour is not all that says so. */
@Composable
private fun Choice(text: String, chosen: Boolean, modifier: Modifier = Modifier, icon: String? = null, onClick: () -> Unit) {
    // The button's own ground is made for the page. On the panel, a plane above it, the two are nearly one colour.
    val colors = ToggleButtonDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHighest)
    ToggleButton(checked = chosen, onCheckedChange = { onClick() }, modifier = modifier.heightIn(min = 48.dp), colors = colors) {
        if (icon != null) { Icon(icon, 20.dp, fill = chosen); Spacer(Modifier.width(8.dp)) }
        Text(text, maxLines = 1)
    }
}

@Composable
private fun Results(wanted: Wanted, panelOpen: Boolean, onFilters: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    var kind by remember { mutableIntStateOf(0) }
    val found = wanted.found()
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle(Words["browse.title"])
        // Made anew with the scheme, since the field moves its own ground to a new one and would be the last to get there.
        key(scheme) {
            TextField(
                value = wanted.text, onValueChange = { wanted.text = it }, singleLine = true, modifier = Modifier.fillMaxWidth().height(64.dp).typedIn(),
                placeholder = { Text(Words["browse.search"], style = MaterialTheme.typography.titleMedium) }, textStyle = MaterialTheme.typography.titleMedium,
                leadingIcon = { Box(Modifier.padding(start = 8.dp)) { Icon("search") } }, shape = CircleShape,
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
                    focusedContainerColor = scheme.surfaceContainerHighest, unfocusedContainerColor = scheme.surfaceContainerHigh,
                ),
            )
        }
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp), itemVerticalAlignment = Alignment.CenterVertically) {
            ToggleButton(checked = panelOpen, onCheckedChange = { onFilters() }, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon("tune", 20.dp)
                Text(if (wanted.count == 0) Words["filters"] else "${Words["filters"]} ${wanted.count}", Modifier.padding(start = 8.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                val kinds = listOf("packs", "mods", "resources", "shaders")
                kinds.forEachIndexed { i, word ->
                    ToggleButton(
                        checked = kind == i, onCheckedChange = { kind = i }, modifier = Modifier.heightIn(min = 48.dp),
                        shapes = when (i) {
                            0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                            kinds.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                            else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                        },
                    ) { Text(Words["kind.$word"], maxLines = 1) }
                }
            }
            Spacer(Modifier.weight(1f))
            Sorting(wanted)
        }
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("${Words["found"]} ${found.size}", style = MaterialTheme.typography.titleLarge)
            FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                wanted.loaders.toList().forEach { Chosen(it) { wanted.loaders -= it } }
                wanted.versions.toList().forEach { Chosen(it) { wanted.versions -= it } }
                wanted.themes.toList().forEach { Chosen(Words["theme.$it"]) { wanted.themes -= it } }
                if (wanted.server) Chosen(Words["filter.server"]) { wanted.server = false }
            }
        }
        if (found.isEmpty()) Nothing(Modifier.fillMaxWidth().weight(1f), wanted)
        else LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 340.dp), modifier = Modifier.weight(1f).clip(MaterialTheme.shapes.extraLarge), contentPadding = PaddingValues(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
        ) { items(found, key = { it.name }) { PackCard(it, Modifier.animateItem()) } }
    }
}

@Composable
private fun Chosen(text: String, onRemove: () -> Unit) {
    InputChip(selected = true, onClick = onRemove, label = { Text(text) }, trailingIcon = { Icon("close", 18.dp) })
}

@Composable
private fun Sorting(wanted: Wanted) {
    var open by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { open = true }, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 48.dp)) {
            Icon("swap_vert", 20.dp)
            Text(Words["sort.${wanted.sort}"], Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleSmall)
        }
        DropdownMenu(open, onDismissRequest = { open = false }, shape = RoundedCornerShape(20.dp)) {
            listOf("popular", "new", "name").forEach { by ->
                DropdownMenuItem(
                    text = { Text(Words["sort.$by"]) }, onClick = { wanted.sort = by; open = false },
                    trailingIcon = { if (by == wanted.sort) Icon("check", 20.dp) },
                )
            }
        }
    }
}

@Composable
private fun PackCard(pack: Pack, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val touch = remember { MutableInteractionSource() }
    val hovered by touch.collectIsHoveredAsState()
    val corner by animateDpAsState(if (hovered) 44.dp else 28.dp, MaterialTheme.motionScheme.fastSpatialSpec())
    val (ground, ink) = when (pack.theme) {
        "tech", "fast" -> scheme.secondaryContainer to scheme.onSecondaryContainer
        "magic" -> scheme.primaryContainer to scheme.onPrimaryContainer
        else -> scheme.tertiaryContainer to scheme.onTertiaryContainer
    }
    Surface(onClick = {}, shape = RoundedCornerShape(corner), color = if (hovered) scheme.surfaceContainerHighest else scheme.surfaceContainer, interactionSource = touch, modifier = modifier) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = SHAPES[PACKS.indexOf(pack) % SHAPES.size].toShape(), color = ground, contentColor = ink, modifier = Modifier.size(80.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(THEMES.first { it.first == pack.theme }.second, 36.dp) }
                }
                Column(Modifier.weight(1f)) {
                    Text(pack.name, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(pack.line, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${pack.loader} ${pack.version}", style = MaterialTheme.typography.labelLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon("download", 16.dp, tint = scheme.onSurfaceVariant)
                        Text("${pack.loads / 1000},${pack.loads % 1000 / 100}K", Modifier.padding(start = 4.dp), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        if (pack.server) { Spacer(Modifier.width(12.dp)); Icon("dns", 16.dp, tint = scheme.onSurfaceVariant) }
                    }
                }
                FilledTonalButton(onClick = {}, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 44.dp)) { Text(Words["install"]) }
            }
        }
    }
}

@Composable
private fun Nothing(modifier: Modifier, wanted: Wanted) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Surface(shape = MaterialShapes.Ghostish.toShape(), color = MaterialTheme.colorScheme.secondaryContainer, modifier = Modifier.size(140.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon("search_off", 60.dp) }
            }
            Text(Words["nothing"], style = MaterialTheme.typography.headlineSmall)
            Text(Words["nothing.line"], style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FilledTonalButton(onClick = { wanted.reset(); wanted.text = "" }, shapes = ButtonDefaults.shapes()) { Text(Words["filters.reset"]) }
        }
    }
}
