@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * Whether to close Mottie, asked beside what was pressed, the way the card of who is playing comes out of the face. In
 * the middle of a large screen the question stood a thousand pixels from the button, over a page gone black for it.
 */
@Composable
fun LeaveCard(open: Boolean, onLeave: () -> Unit, onStay: () -> Unit, modifier: Modifier) {
    val motion = MaterialTheme.motionScheme
    if (open) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onStay() } })
    AnimatedVisibility(
        open, modifier.padding(start = 104.dp, bottom = 20.dp),
        enter = scaleIn(motion.defaultSpatialSpec(), initialScale = 0.5f, transformOrigin = FROM_RAIL) + fadeIn(motion.fastEffectsSpec()),
        exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.7f, transformOrigin = FROM_RAIL) + fadeOut(motion.fastEffectsSpec()),
    ) {
        Surface(shape = RoundedCornerShape(36.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 12.dp, modifier = Modifier.pointerInput(Unit) { detectTapGestures {} }) {
            Column(Modifier.width(340.dp).padding(20.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text(Words["leave.title"], Modifier.padding(start = 8.dp, top = 4.dp), style = MaterialTheme.typography.headlineSmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onLeave, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text(Words["leave"], style = MaterialTheme.typography.titleMedium) }
                    FilledTonalButton(onClick = onStay, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 56.dp)) { Text(Words["cancel"], style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
    }
}

/** The lower left corner, where the rail's last button is. */
private val FROM_RAIL = TransformOrigin(0f, 0.85f)
