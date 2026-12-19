@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.then
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import dev.hivens.jvm.AutomaticHeap
import dev.hivens.launch.JvmHeapArgs
import dev.hivens.launch.api.LaunchDefaults
import dev.hivens.launch.api.LaunchKeys
import dev.hivens.machine.SystemMemory
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.services.SettingsChange
import kotlinx.coroutines.flow.drop
import kotlin.math.roundToInt

/** What a game is launched with where its pack sets nothing. The launch keeps it, and both launchers read it there. */
@Composable
internal fun launchDefaults(): LaunchDefaults = rememberScopedSource(LaunchKeys.Defaults).valueOrNull() ?: LaunchDefaults()

/** What stands on the tile of the section. */
internal fun LaunchDefaults.line(): String = listOfNotNull(
    JvmHeapArgs.maxIn(jvmArgs).lastOrNull() ?: if (setsMemory) gigabytes(memoryMb) else Words["memory.auto.now"],
    if (fullScreen) Words["window.full.now"] else if (hasWindowSize) "$windowWidth×$windowHeight" else null,
).joinToString()

/** Megabytes as gigabytes, to the half the slider moves by. */
internal fun gigabytes(mb: Int): String {
    val tenths = (mb * 10f / GB).roundToInt()
    return (if (tenths % 10 == 0) "${tenths / 10}" else "${tenths / 10},${tenths % 10}") + " ${Words["gb"]}"
}

@Composable
internal fun GameSettings() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val now = launchDefaults()
    val update = rememberScopedCommand(LaunchKeys.UpdateDefaults)
    val set: ((LaunchDefaults) -> LaunchDefaults) -> Unit = { change -> update?.invoke(SettingsChange { change(it) }) }
    Memory(now, set)
    Window(now, set)
    Arguments(now, set)
}

@Composable
private fun Memory(now: LaunchDefaults, set: ((LaunchDefaults) -> LaunchDefaults) -> Unit) {
    val typed = JvmHeapArgs.maxIn(now.jvmArgs)
    var held by remember(now.memoryMb) { mutableStateOf(now.memoryMb) }
    Tile(Words["memory.title"], after = {
        val amount = if (typed.isNotEmpty()) typed.joinToString(" ") else if (now.setsMemory) gigabytes(held) else return@Tile
        Text(amount, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
    }) {
        if (typed.isNotEmpty()) {
            Text(Words["memory.typed"], style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Tile
        }
        OneOf(listOf(Words["memory.auto"], Words["memory.own"]), if (now.setsMemory) 1 else 0) { own ->
            if (own == 0) set { it.copy(memoryMb = LaunchDefaults.AUTOMATIC_MEMORY) }
            else if (!now.setsMemory) set { it.copy(memoryMb = stepped(AutomaticHeap.compute(SystemMemory.heapBudgetMb()).toFloat())) }
        }
        if (!now.setsMemory) return@Tile
        val top = remember { maxOf(stepped(SystemMemory.heapBudgetMb() * SHARE), LEAST + HALF) }
        val range = LEAST.toFloat()..maxOf(top, now.memoryMb).toFloat()
        val state = remember(range) { SliderState(held.toFloat(), 0, range) }
        SideEffect { if (state.value != held.toFloat()) state.value = held.toFloat() }
        Slider(state, { held = stepped(it) }, Modifier.fillMaxWidth(), onValueChangeFinished = { set { it.copy(memoryMb = held) } })
    }
}

private fun stepped(mb: Float): Int = maxOf((mb / HALF).roundToInt() * HALF, LEAST)

@Composable
private fun Window(now: LaunchDefaults, set: ((LaunchDefaults) -> LaunchDefaults) -> Unit) {
    Tile(Words["window.title"]) {
        OneOf(listOf(Words["window.plain"], Words["window.size"], Words["window.full"]), if (now.fullScreen) 2 else if (now.hasWindowSize) 1 else 0) { kind ->
            set {
                when (kind) {
                    0 -> it.copy(fullScreen = false, windowWidth = null, windowHeight = null)
                    1 -> it.copy(fullScreen = false, windowWidth = it.windowWidth ?: WIDTH, windowHeight = it.windowHeight ?: HEIGHT)
                    else -> it.copy(fullScreen = true)
                }
            }
        }
        if (now.hasWindowSize && !now.fullScreen) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Side(Words["window.width"], now.windowWidth ?: WIDTH, Modifier.weight(1f)) { side -> set { it.copy(windowWidth = side) } }
            Text("×", style = MaterialTheme.typography.titleLarge)
            Side(Words["window.height"], now.windowHeight ?: HEIGHT, Modifier.weight(1f)) { side -> set { it.copy(windowHeight = side) } }
        }
    }
}

/** One side of the window in pixels. What cannot be a size is marked and not kept. */
@Composable
private fun Side(name: String, pixels: Int, modifier: Modifier, onSet: (Int) -> Unit) {
    val text = rememberTextFieldState("$pixels")
    fun read() = text.text.toString().toIntOrNull()?.takeIf { it in SIDES }
    LaunchedEffect(text) { snapshotFlow { read() }.drop(1).collect { if (it != null) onSet(it) } }
    OutlinedTextField(
        text, modifier.typedIn(), label = { Text(name) }, isError = read() == null, shape = FIELD, lineLimits = TextFieldLineLimits.SingleLine,
        inputTransformation = InputTransformation.then { if (length > 5 || asCharSequence().any { !it.isDigit() }) revertAllChanges() },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
    )
}

@Composable
private fun Arguments(now: LaunchDefaults, set: ((LaunchDefaults) -> LaunchDefaults) -> Unit) = Tile(Words["arguments.title"]) {
    val text = rememberTextFieldState(now.jvmArgs.orEmpty())
    LaunchedEffect(text) {
        snapshotFlow { text.text.toString() }.drop(1).collect { typed -> set { it.copy(jvmArgs = typed.trim().ifEmpty { null }) } }
    }
    OutlinedTextField(
        text, Modifier.fillMaxWidth().typedIn(), shape = FIELD,
        lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
    )
}

private const val GB = 1024
private const val HALF = GB / 2
private const val LEAST = GB

/** The part of the machine's memory a game can be given with room left for the system, as Andromeda has it. */
private const val SHARE = 0.75f
private const val WIDTH = 1280
private const val HEIGHT = 720
private val SIDES = 100..10000
