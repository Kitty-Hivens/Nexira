@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.CircularWavyProgressIndicator
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.opener.api.Opener
import java.nio.file.Path

/**
 * The settings of the launcher, and of nothing else: what belongs to a pack is set where the pack is. Comes out of its
 * button on the rail and takes the room it needs, so the page stays in sight beside it.
 */
@Composable
fun SettingsPanel(open: Boolean, kept: Kept, javas: Javas, data: Path, onDismiss: () -> Unit, modifier: Modifier) {
    var there by remember { mutableStateOf(false) }
    val shown = remember { Animatable(0f) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(open) {
        if (open) {
            there = true
            javas.look()
            // Composed for the first time it holds the thread that draws longer than the whole movement lasts, and what
            // was seen of the movement was its end. It starts once the panel has been drawn.
            repeat(2) { withFrameNanos { } }
            focus.requestFocus()
        }
        // With no bounce: a plane this large thrown past its size goes over the rail and the edge of the window.
        shown.animateTo(if (open) 1f else 0f, spring(Spring.DampingRatioNoBouncy, if (open) 700f else 1400f))
        if (!open) there = false
    }
    if (!there) return
    if (open) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } })
    Surface(
        shape = RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 12.dp,
        modifier = modifier.padding(start = 104.dp, top = 20.dp, end = 20.dp, bottom = 20.dp)
            .graphicsLayer {
                alpha = shown.value
                transformOrigin = TransformOrigin(0f, 1f)
                scaleX = 0.92f + 0.08f * shown.value
                scaleY = scaleX
            }
            .pointerInput(Unit) { detectTapGestures {} }
            .onPreviewKeyEvent { event -> (event.key == Key.Escape && event.type == KeyEventType.KeyDown).also { if (it) onDismiss() } }
            .focusRequester(focus).focusable(),
    ) {
        BoxWithConstraints(Modifier.widthIn(max = 900.dp)) {
            val beside = maxWidth >= 760.dp
            Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text(Words["nav.settings"], Modifier.padding(start = 4.dp), style = MaterialTheme.typography.headlineLarge)
                if (beside) Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    JavaTile(javas, Modifier.weight(1.2f).fillMaxHeight())
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { Others(kept, data) }
                } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Others(kept, data)
                    JavaTile(javas, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Others(kept: Kept, data: Path) {
    ThemeTile()
    if (LocalDesk.current?.hasTray == true) Tile(Words["close.title"], "select_window_2") {
        Either(Words["close.tray"], Words["close.quit"], first = kept.hides) { kept.hides(it) }
    }
    Tile(Words["data.title"], "folder") {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(atHome(data), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val opener = Opener.found
            if (opener != null) FilledTonalButton(onClick = { opener.open(data) }, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 48.dp)) { Text(Words["data.open"]) }
        }
    }
}

/** [path] the way a person writes it, with the home folder short. */
internal fun atHome(path: Path, home: Path = Path.of(System.getProperty("user.home"))): String =
    if (path.startsWith(home) && path != home) "~/${home.relativize(path).joinToString("/")}" else path.toString()

@Composable
private fun Tile(title: String, icon: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Surface(shape = RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                Icon(icon, 26.dp, fill = false, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            content()
        }
    }

/** Two answers to one question, as one button in two halves. */
@Composable
private fun Either(one: String, other: String, first: Boolean, onPick: (first: Boolean) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
    ToggleButton(first, { onPick(true) }, Modifier.weight(1f).heightIn(min = 48.dp), shapes = ButtonGroupDefaults.connectedLeadingButtonShapes()) { Text(one, maxLines = 1) }
    ToggleButton(!first, { onPick(false) }, Modifier.weight(1f).heightIn(min = 48.dp), shapes = ButtonGroupDefaults.connectedTrailingButtonShapes()) { Text(other, maxLines = 1) }
}

@Composable
private fun ThemeTile() = Tile(Words["theme.title"], "contrast") {
    val light = LocalLight.current
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Little(remember { darkColorScheme() }, Words["theme.dark"], !light.value, Modifier.weight(1f)) { light.value = false }
        Little(remember { expressiveLightColorScheme() }, Words["theme.light"], light.value, Modifier.weight(1f)) { light.value = true }
    }
}

/** Mottie in small, as she would be in [scheme]. */
@Composable
private fun Little(scheme: ColorScheme, name: String, chosen: Boolean, modifier: Modifier, onPick: () -> Unit) =
    Surface(onClick = onPick, shape = RoundedCornerShape(if (chosen) 28.dp else 14.dp), color = scheme.surface, contentColor = scheme.onSurface, modifier = modifier) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Box(Modifier.size(40.dp).background(scheme.primary, MaterialShapes.Clover4Leaf.toShape()))
                if (chosen) Icon("check_circle", tint = scheme.primary)
                else Box(Modifier.width(28.dp).height(8.dp).background(scheme.outlineVariant, CircleShape))
            }
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
    }

/** The Javas, a row for each major. Which one a pack runs on is the pack's loader's to say, so there is none to choose. */
@Composable
private fun JavaTile(javas: Javas, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(32.dp), color = scheme.primaryContainer, modifier = modifier) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("Java", style = MaterialTheme.typography.headlineLarge)
                    Text(Words["java.line"], style = MaterialTheme.typography.bodyLarge)
                }
                Surface(shape = MaterialShapes.Cookie9Sided.toShape(), color = scheme.primary, modifier = Modifier.size(72.dp)) { Box(contentAlignment = Alignment.Center) { Icon("coffee", 34.dp) } }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                javas.majors.forEachIndexed { i, major ->
                    val top = if (i == 0) 22.dp else 6.dp
                    val bottom = if (i == javas.majors.lastIndex) 22.dp else 6.dp
                    Surface(shape = RoundedCornerShape(top, top, bottom, bottom), color = scheme.onPrimaryContainer.copy(alpha = 0.1f), contentColor = scheme.onPrimaryContainer) { OneJava(major, javas) }
                }
            }
        }
    }
}

@Composable
private fun OneJava(major: Int, javas: Javas) {
    val runtime = javas.here?.get(major)
    val percent = javas.coming[major]
    Row(Modifier.fillMaxWidth().heightIn(min = 76.dp).padding(start = 18.dp, end = 10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Text("$major", Modifier.width(52.dp), style = MaterialTheme.typography.displaySmall, maxLines = 1, softWrap = false)
        Column(Modifier.weight(1f)) {
            Text(Words["java.$major"], style = MaterialTheme.typography.titleMedium)
            Text(
                when {
                    percent != null -> Words["java.coming"].format(percent)
                    major in javas.failed -> Words["java.failed"]
                    runtime != null -> "${runtime.version}, ${room(runtime.bytes)}"
                    javas.here == null -> ""
                    else -> Words["java.none"]
                },
                style = MaterialTheme.typography.bodyMedium, color = LocalContentColor.current.copy(alpha = 0.8f),
            )
        }
        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
            when {
                percent != null && percent > 0 -> CircularWavyProgressIndicator({ percent / 100f }, Modifier.size(36.dp), color = LocalContentColor.current, trackColor = Color.Transparent)
                javas.isBusy(major) -> LoadingIndicator(Modifier.size(36.dp), color = LocalContentColor.current)
                runtime != null -> IconButton(onClick = { javas.remove(major) }, shapes = IconButtonDefaults.shapes()) { Icon("delete", fill = false) }
                javas.here != null -> IconButton(onClick = { javas.bring(major) }, shapes = IconButtonDefaults.shapes()) { Icon("download") }
            }
        }
    }
}
