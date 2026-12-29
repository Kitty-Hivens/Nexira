@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.toPath
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import dev.hivens.ui.skin3d.Cycles
import dev.hivens.ui.skin3d.PoseSource
import dev.hivens.ui.skin3d.Poses
import dev.hivens.ui.skin3d.SkinView3D
import dev.hivens.ui.skin3d.SkinViewState
import dev.hivens.ui.skin3d.asSource
import dev.hivens.ui.skin3d.layered
import kotlinx.coroutines.launch
import kotlin.math.PI

private enum class Posing(val word: String, val icon: String) {
    Stand("pose.stand", "accessibility_new"),
    Wave("pose.wave", "waving_hand"),
    Sit("pose.sit", "chair"),
    Cover("pose.cover", "visibility_off"),
    Walk("pose.walk", "directions_walk"),
    ;

    fun source(): PoseSource = when (this) {
        Stand -> Cycles.idle()
        Wave -> layered(Poses.Wave.asSource(), Cycles.handWave())
        Sit -> Poses.Sit.asSource()
        Cover -> Poses.FaceCover.asSource()
        Walk -> Cycles.walk()
    }
}

/** What stands behind a figure. Each skin has its own, so the change of one is seen across the room. */
private val BACKDROPS = listOf(
    MaterialShapes.Cookie9Sided, MaterialShapes.Sunny, MaterialShapes.Clover4Leaf, MaterialShapes.SoftBurst, MaterialShapes.Cookie6Sided,
    MaterialShapes.Flower, MaterialShapes.Puffy, MaterialShapes.Cookie12Sided, MaterialShapes.Gem, MaterialShapes.Clover8Leaf,
)

private const val REST_YAW = 0.42f
private const val TURN = (2.0 * PI).toFloat()

/** Text that gives way to the next: the old one is gone before the new one comes, so the two are never read through each other. */
@Composable
private fun Changing(text: String, line: @Composable (String) -> Unit) {
    val spec = MaterialTheme.motionScheme.fastEffectsSpec<Float>()
    val there = remember { Animatable(1f) }
    var shown by remember { mutableStateOf(text) }
    LaunchedEffect(text) {
        if (shown != text) there.animateTo(0f, spec)
        shown = text
        there.animateTo(1f, spec)
    }
    // Modulated, since a layer of its own would cut the letters at the edge of the line.
    Box(Modifier.graphicsLayer { alpha = there.value; compositingStrategy = CompositingStrategy.ModulateAlpha }) { line(shown) }
}

/** The figure in its light with what is said about it, how it stands, and the one button that wears it. */
@Composable
fun Stage(
    look: Look, cape: Look?, chosen: Look?, at: Int, fromBehind: Boolean, worn: Boolean, dressing: Boolean, canWear: Boolean, trouble: String?,
    onTakeOff: (() -> Unit)?, onWear: () -> Unit, onRename: (String) -> Unit, onRemove: () -> Unit, modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val state = remember { SkinViewState(initialYaw = REST_YAW, initialPitch = 0.1f, initialAnimation = Cycles.idle()) }
    var posing by remember { mutableStateOf(Posing.Stand) }

    // A change turns the figure round once while the shape behind it flows into the next one.
    var from by remember { mutableIntStateOf(at) }
    var to by remember { mutableIntStateOf(at) }
    val flow = remember { Animatable(1f) }
    LaunchedEffect(at) {
        if (at == to) return@LaunchedEffect
        from = to
        to = at
        flow.snapTo(0f)
        launch { flow.animateTo(1f, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow)) }
        Animatable(REST_YAW - TURN).animateTo(REST_YAW, spring(dampingRatio = 0.78f, stiffness = 90f)) { state.yaw = value }
    }
    // A cape hangs on the back, so that is the side shown while one is being chosen.
    val facing = if (fromBehind) REST_YAW + TURN / 2f else REST_YAW
    LaunchedEffect(fromBehind) {
        if (state.yaw != facing) Animatable(state.yaw).animateTo(facing, spring(dampingRatio = 0.78f, stiffness = 90f)) { state.yaw = value }
    }
    val morph = remember(from, to) { Morph(BACKDROPS[from.mod(BACKDROPS.size)].normalized(), BACKDROPS[to.mod(BACKDROPS.size)].normalized()) }
    val path = remember { Path() }
    val back by animateInScheme(if (worn) scheme.primaryContainer else scheme.tertiaryContainer)
    val rim by animateInScheme(if (worn) scheme.primary else scheme.tertiary)

    Box(modifier.clip(MaterialTheme.shapes.extraLarge).background(scheme.surfaceContainerLow)) {
        Box(
            Modifier.fillMaxSize().drawBehind {
                val side = minOf(size.width * 0.98f, size.height * 0.74f)
                val shape = morph.toPath(flow.value.coerceIn(0f, 1f), path)
                translate((size.width - side) / 2f, size.height * 0.46f - side / 2f) {
                    rotate((to + flow.value - 1f) * 24f, pivot = Offset(side / 2f, side / 2f)) {
                        scale(side, side, pivot = Offset.Zero) { drawPath(shape, back) }
                    }
                }
            },
        )
        SkinView3D(
            look.picture, rim, moves = true, Modifier.fillMaxSize(), autoSpin = false, cape = cape?.picture, state = state, zoomable = true,
            margins = PaddingValues(top = 76.dp, bottom = 104.dp),
        )

        // Brought near, the figure stands behind the words, so it goes into the stage's own dark under them.
        val near by remember { derivedStateOf { state.zoom > 1.08f } }
        val veil by animateFloatAsState(if (near && chosen != null) 1f else 0f)
        val plane = scheme.surfaceContainerLow
        Box(Modifier.fillMaxWidth().height(190.dp).drawBehind { drawRect(Brush.verticalGradient(0f to plane, 0.5f to plane.copy(alpha = 0.86f), 1f to plane.copy(alpha = 0f)), alpha = veil) })
        Column(Modifier.align(Alignment.TopStart).padding(horizontal = 32.dp, vertical = 26.dp)) {
            // The two lines change for reasons of their own, so each goes by itself. Nothing is cut at the edge of
            // the line it leaves, and the one leaving is gone before the next is there to be read through it.
            Changing(if (chosen == null) "" else Words[if (worn) "worn.line" else "trying.line"]) { line ->
                Text(line, style = MaterialTheme.typography.titleMedium, color = rim)
            }
            Changing(chosen?.name.orEmpty()) { name ->
                Text(name, style = MaterialTheme.typography.displayMedium, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Column(Modifier.align(Alignment.CenterEnd).padding(end = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Tools {
                IconButton(onClick = { state.zoomBy(1.5f) }, shapes = IconButtonDefaults.shapes()) { Icon("add") }
                IconButton(onClick = { state.zoomBy(1f / 1.5f) }, shapes = IconButtonDefaults.shapes()) { Icon("remove") }
                IconButton(onClick = { state.zoomOut() }, shapes = IconButtonDefaults.shapes(), enabled = state.zoom != 1f) { Icon("fit_screen") }
            }
            if (chosen?.own == true) Tools {
                var renaming by remember { mutableStateOf(false) }
                var removing by remember { mutableStateOf(false) }
                IconButton(onClick = { renaming = true }, shapes = IconButtonDefaults.shapes()) { Icon("edit") }
                IconButton(onClick = { removing = true }, shapes = IconButtonDefaults.shapes()) { Icon("delete") }
                if (renaming) Rename(chosen.name, onDone = { renaming = false; it?.let(onRename) })
                if (removing) Remove(chosen.name, onDone = { removing = false; if (it) onRemove() })
            }
        }

        if (trouble != null) Surface(
            shape = MaterialTheme.shapes.large, color = scheme.surfaceContainerHighest, contentColor = scheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.BottomCenter).padding(start = 24.dp, end = 24.dp, bottom = 100.dp),
        ) { Text(trouble, Modifier.padding(horizontal = 18.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyLarge) }
        Row(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = MaterialTheme.shapes.extraLarge, color = scheme.surfaceContainerHighest, shadowElevation = 3.dp) {
                Row(Modifier.padding(8.dp), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    Posing.entries.forEachIndexed { i, pose ->
                        ToggleButton(
                            checked = pose == posing,
                            onCheckedChange = { posing = pose; state.play(pose.source()) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            shapes = when (i) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                Posing.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                        ) {
                            Icon(pose.icon, 22.dp, fill = pose == posing)
                            if (pose == posing) Text(Words[pose.word], Modifier.padding(start = 8.dp), maxLines = 1)
                        }
                    }
                }
            }
            Button(
                onClick = if (worn && onTakeOff != null) onTakeOff else onWear,
                shapes = ButtonDefaults.shapesFor(ButtonDefaults.MediumContainerHeight),
                modifier = Modifier.heightIn(min = 64.dp),
                enabled = canWear && (!worn || onTakeOff != null) && !dressing,
                colors = ButtonDefaults.buttonColors(disabledContainerColor = scheme.surfaceContainerHighest, disabledContentColor = scheme.onSurfaceVariant),
                contentPadding = ButtonDefaults.contentPaddingFor(ButtonDefaults.MediumContainerHeight),
            ) {
                if (dressing) LoadingIndicator(Modifier.size(28.dp)) else Icon(if (worn && onTakeOff == null) "check" else "checkroom", 24.dp)
                Text(Words[if (!worn) "wear" else if (onTakeOff != null) "takeoff" else "worn"], Modifier.padding(start = 10.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Buttons that stand in a column at the edge of the stage. */
@Composable
private fun Tools(buttons: @Composable () -> Unit) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHighest, shadowElevation = 3.dp) {
        Column(Modifier.padding(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) { buttons() }
    }
}

/** Asks for another name, and hands it over, or null where the person thought better of it. */
@Composable
private fun Rename(name: String, onDone: (String?) -> Unit) {
    var text by remember { mutableStateOf(TextFieldValue(name, TextRange(0, name.length))) }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        title = { Text(Words["rename.title"]) },
        text = {
            val field = remember { FocusRequester() }
            TypeAtOnce(field)
            OutlinedTextField(
                text, { text = it }, Modifier.focusRequester(field), singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done), keyboardActions = KeyboardActions { if (text.text.isNotBlank()) onDone(text.text.trim()) },
            )
        },
        confirmButton = { TextButton(onClick = { onDone(text.text.trim()) }, enabled = text.text.isNotBlank(), shapes = ButtonDefaults.shapes()) { Text(Words["rename"]) } },
        dismissButton = { TextButton(onClick = { onDone(null) }, shapes = ButtonDefaults.shapes()) { Text(Words["cancel"]) } },
    )
}

/** Asks before the file of a look is deleted. Deleting is a filled button and staying is plain text, which tells them apart by more than their hues. */
@Composable
internal fun Remove(name: String, onDone: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = { onDone(false) },
        title = { Text(Words["remove.title"]) },
        text = { Text("$name. ${Words["remove.line"]}") },
        confirmButton = {
            Button(onClick = { onDone(true) }, shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.buttonColors(containerColor = scheme.error, contentColor = scheme.onError)) { Text(Words["remove"]) }
        },
        dismissButton = { TextButton(onClick = { onDone(false) }, shapes = ButtonDefaults.shapes()) { Text(Words["cancel"]) } },
    )
}
