@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.rememberScrollbarAdapter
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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.expressiveLightColorScheme
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import coil3.SingletonImageLoader
import coil3.compose.LocalPlatformContext
import dev.hivens.opener.api.Opener
import java.nio.file.Path
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The settings of the launcher, and of nothing else: what belongs to a pack is set where the pack is. Comes out of its
 * button on the rail and takes the room it needs, so the page stays in sight beside it.
 */
@Composable
fun SettingsPanel(open: Boolean, kept: Kept, games: Games, javas: Javas, data: Path, onDismiss: () -> Unit, modifier: Modifier) {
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
    var part by remember { mutableStateOf<Part?>(null) }
    // What was pressed to come here is gone with what it stood on, and the keyboard with it.
    LaunchedEffect(part) { if (open && shown.value > 0f) focus.requestFocus() }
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
            .onPreviewKeyEvent { event -> (event.key == Key.Escape && event.type == KeyEventType.KeyDown).also { if (it) if (part != null) part = null else onDismiss() } }
            .focusRequester(focus).focusable(),
    ) {
        val scroll = remember(part) { ScrollState(0) }
        Box(Modifier.width(640.dp).animateContentSize(spring(Spring.DampingRatioNoBouncy, 700f), Alignment.BottomStart)) {
            Column(Modifier.verticalScroll(scroll).padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Head(part) { part = null }
                when (part) {
                    null -> Parts(kept, games, javas, data) { part = it }
                    Part.Look -> Look(kept)
                    Part.Game -> GameSettings(games)
                    Part.Behaviour -> Behaviour(kept)
                    Part.Java -> Javas(javas)
                    Part.Storage -> Storage(data)
                }
            }
            if (scroll.maxValue in 1 until Int.MAX_VALUE) Box(Modifier.matchParentSize()) { Bar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).padding(vertical = 32.dp, horizontal = 6.dp)) }
        }
    }
}

/** What the settings are sorted by. Each is a tile that says how things stand, and opens into its settings. */
private enum class Part(val word: String, val icon: String) {
    Look("look", "palette"), Game("game", "sports_esports"), Behaviour("behaviour", "web_asset"), Storage("storage", "folder"), Java("java", "coffee"),
}

@Composable
private fun Head(part: Part?, onBack: () -> Unit) = Row(Modifier.heightIn(min = 48.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
    if (part != null) IconButton(onClick = onBack, shapes = IconButtonDefaults.shapes()) { Icon("arrow_back") }
    Text(Words[if (part == null) "nav.settings" else "part.${part.word}"], Modifier.padding(start = if (part == null) 4.dp else 0.dp), style = MaterialTheme.typography.headlineLarge)
}

@Composable
private fun Parts(kept: Kept, games: Games, javas: Javas, data: Path, onOpen: (Part) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val light = LocalLight.current.value
    val tray = LocalDesk.current?.hasTray == true
    fun state(part: Part): String = when (part) {
        Part.Look -> Words["theme.${themeOf(light, kept.black)}"] + if (kept.scale == 100) "" else ", ${kept.scale}%"
        Part.Game -> games.now.line()
        Part.Behaviour -> Words[if (kept.hides && tray) "close.tray.now" else "close.quit.now"]
        Part.Storage -> atHome(data)
        Part.Java -> javas.here?.keys?.sorted()?.joinToString().orEmpty().ifEmpty { if (javas.here == null) "" else Words["java.none"] }
    }
    Part.entries.chunked(2).forEach { pair ->
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            pair.forEach { part ->
                // The look is what people come for, so it is the one in colour.
                val first = part == Part.Look
                val scheme = MaterialTheme.colorScheme
                Surface(
                    onClick = { onOpen(part) }, shape = RoundedCornerShape(28.dp), color = if (first) scheme.primaryContainer else scheme.surfaceContainerHighest,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                ) {
                    val sign = @Composable {
                        Surface(shape = MaterialShapes.Cookie9Sided.toShape(), color = if (first) scheme.primary else scheme.secondaryContainer, modifier = Modifier.size(52.dp)) {
                            Box(contentAlignment = Alignment.Center) { Icon(part.icon, 26.dp) }
                        }
                    }
                    val words = @Composable {
                        Column {
                            Text(Words["part.${part.word}"], style = MaterialTheme.typography.titleLarge)
                            Text(state(part), style = MaterialTheme.typography.bodyLarge, color = LocalContentColor.current.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    // One with nobody beside it lies flat: standing, it would be the largest of them, and it is the last.
                    if (pair.size > 1) Column(Modifier.padding(20.dp), Arrangement.spacedBy(20.dp)) { sign(); words() }
                    else Row(Modifier.padding(horizontal = 20.dp, vertical = 14.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) { sign(); words() }
                }
            }
        }
    }
}

private fun themeOf(light: Boolean, black: Boolean) = if (light) "light" else if (black) "black" else "dark"

@Composable
private fun Look(kept: Kept) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val light = LocalLight.current
    val now = themeOf(light.value, kept.black)
    Tile(Words["theme.title"]) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Little(remember { darkColorScheme() }, Words["theme.dark"], now == "dark", Modifier.weight(1f)) { kept.black(false); light.value = false }
            Little(remember { blackColorScheme() }, Words["theme.black"], now == "black", Modifier.weight(1f)) { kept.black(true); light.value = false }
            Little(remember { expressiveLightColorScheme() }, Words["theme.light"], now == "light", Modifier.weight(1f)) { light.value = true }
        }
    }
    // Taken up once it is let go of: the slider itself grows with everything, and would run from under the pointer.
    var held by remember(kept.scale) { mutableStateOf(kept.scale) }
    Tile(Words["scale.title"], after = { Text("$held%", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary) }) {
        val state = remember { SliderState(held.toFloat(), 0, Kept.SCALES.first.toFloat()..Kept.SCALES.last.toFloat()) }
        SideEffect { if (state.value != held.toFloat()) state.value = held.toFloat() }
        Slider(state, { held = (it / STEP).roundToInt() * STEP }, Modifier.fillMaxWidth(), onValueChangeFinished = { kept.scale(held) })
    }
}

/** Hundredths the scale is moved by. */
private const val STEP = 5

@Composable
private fun Behaviour(kept: Kept) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Tile(Words["opens.title"]) {
        val places = listOf(null, "browse", "wardrobe")
        OneOf(places.map { Words["opens.${it ?: "last"}"] }, places.indexOf(kept.opensOn).coerceAtLeast(0)) { kept.opensOn(places[it]) }
    }
    if (LocalDesk.current?.hasTray == true) Tile(Words["close.title"]) {
        OneOf(listOf(Words["close.tray"], Words["close.quit"]), if (kept.hides) 0 else 1) { kept.hides(it == 0) }
    }
}

@Composable
private fun Storage(data: Path) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val opener = Opener.found
    Tile(Words["data.title"], after = { if (opener != null) FilledTonalButton(onClick = { opener.open(data) }, shapes = ButtonDefaults.shapes()) { Text(Words["data.open"]) } }) {
        Text(atHome(data), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    val loader = SingletonImageLoader.get(LocalPlatformContext.current)
    val scope = rememberCoroutineScope()
    var kept by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(loader) { kept = withContext(Dispatchers.IO) { loader.diskCache?.size ?: 0L } }
    Tile(Words["pictures.title"], after = {
        FilledTonalButton(
            onClick = { scope.launch { kept = withContext(Dispatchers.IO) { loader.diskCache?.clear(); loader.diskCache?.size ?: 0L }; loader.memoryCache?.clear() } },
            enabled = (kept ?: 0L) > 0L, shapes = ButtonDefaults.shapes(),
        ) { Text(Words["pictures.clear"]) }
    }) {
        Text(kept?.let(::room).orEmpty(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** [path] the way a person writes it, with the home folder short. */
internal fun atHome(path: Path, home: Path = Path.of(System.getProperty("user.home"))): String =
    if (path.startsWith(home) && path != home) "~/${home.relativize(path).joinToString("/")}" else path.toString()

@Composable
internal fun Tile(title: String, after: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) =
    Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                after()
            }
            content()
        }
    }

/** The answers to one question, as one button in as many parts. */
@Composable
internal fun OneOf(answers: List<String>, chosen: Int, onPick: (Int) -> Unit) = Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
    answers.forEachIndexed { i, answer ->
        ToggleButton(
            i == chosen, { onPick(i) }, Modifier.weight(1f).heightIn(min = 48.dp),
            shapes = when (i) {
                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                answers.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
            },
        ) { Text(answer, maxLines = 1) }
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

/** A row for each major. Which one a pack runs on is the pack's loader's to say, so there is none to choose. */
@Composable
private fun Javas(javas: Javas) = Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
    javas.majors.forEachIndexed { i, major ->
        val top = if (i == 0) 28.dp else 6.dp
        val bottom = if (i == javas.majors.lastIndex) 28.dp else 6.dp
        Surface(shape = RoundedCornerShape(top, top, bottom, bottom), color = MaterialTheme.colorScheme.surfaceContainerHighest) { OneJava(major, javas) }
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
