@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** One question with two answers of one size, staying on the left and [yes] on the right, under a sign of what it is about. */
@Composable
fun Ask(icon: String, title: String, yes: String, onYes: () -> Unit, onNo: () -> Unit, line: String? = null) = BasicAlertDialog(onNo) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(40.dp), color = scheme.surfaceContainerHigh) {
        Column(Modifier.width(400.dp).padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Surface(shape = MaterialShapes.Cookie9Sided.toShape(), color = scheme.primaryContainer, modifier = Modifier.size(104.dp)) {
                Box(contentAlignment = Alignment.Center) { Icon(icon, 44.dp) }
            }
            Text(title, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
            if (line != null) Text(line, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalButton(onClick = onNo, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 60.dp)) { Text(Words["cancel"], style = MaterialTheme.typography.titleMedium) }
                Button(onClick = onYes, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f).heightIn(min = 60.dp)) { Text(yes, style = MaterialTheme.typography.titleMedium) }
            }
        }
    }
}
