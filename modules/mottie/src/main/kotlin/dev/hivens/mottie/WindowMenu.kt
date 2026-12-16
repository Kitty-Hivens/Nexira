@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.hivens.platform.api.WindowVisibility

/**
 * The button in the corner and what comes out under it: the scheme and the window, which nothing else on the page is
 * about. Each has its name beside the picture, since putting away and closing are not told apart by one. What cannot be
 * done to the window is not offered.
 */
@Composable
fun WindowMenu(open: Boolean, onOpen: (Boolean) -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val light = LocalLight.current
    val desk = LocalDesk.current
    val turn by animateFloatAsState(if (open) 180f else 0f, motion.defaultSpatialSpec())

    if (open) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onOpen(false) } })
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.End) {
        FilledTonalIconButton(onClick = { onOpen(!open) }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(BUTTON)) {
            Box(Modifier.graphicsLayer { rotationZ = turn }) { Icon("keyboard_arrow_down") }
        }
        AnimatedVisibility(
            open,
            enter = scaleIn(motion.defaultSpatialSpec(), initialScale = 0.4f, transformOrigin = FROM_BUTTON) + fadeIn(motion.fastEffectsSpec()),
            exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.6f, transformOrigin = FROM_BUTTON) + fadeOut(motion.fastEffectsSpec()),
        ) {
            Surface(shape = RoundedCornerShape(32.dp), color = scheme.surfaceContainerHigh, shadowElevation = 12.dp) {
                Column(Modifier.width(256.dp).padding(8.dp)) {
                    fun then(what: () -> Unit) = { onOpen(false); what() }
                    Entry(if (light.value) "dark_mode" else "light_mode", Words[if (light.value) "scheme.dark" else "scheme.light"]) { light.value = !light.value }
                    if (desk != null) {
                        val now by desk.state.collectAsState()
                        val whole = now.visibility == WindowVisibility.Maximized
                        if (now.allows.minimizable) Entry("remove", Words["window.minimize"], onClick = then(desk::minimize))
                        if (now.allows.maximizable) Entry(if (whole) "close_fullscreen" else "open_in_full", Words[if (whole) "window.restore" else "window.maximize"], onClick = then(desk::maximize))
                        if (desk.hides) Entry("move_to_inbox", Words["window.hide"], onClick = then(desk::hide))
                        HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), color = scheme.outlineVariant)
                        Entry("close", Words["window.quit"], scheme.error, desk::quit)
                    }
                }
            }
        }
    }
}

private val BUTTON = 52.dp

/** The middle of the button over the panel's right end. */
private val FROM_BUTTON = TransformOrigin(0.9f, 0f)

@Composable
private fun Entry(icon: String, text: String, ink: Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    Surface(onClick = onClick, shape = RoundedCornerShape(24.dp), color = Color.Transparent, contentColor = ink, modifier = Modifier.fillMaxWidth().height(52.dp)) {
        Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon)
            Text(text, maxLines = 1, style = MaterialTheme.typography.titleMedium)
        }
    }
}
