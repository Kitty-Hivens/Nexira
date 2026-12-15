@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.bench.wardrobe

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull

private val ICONS = mapOf(AccountKeys.SMARTYCRAFT to "sports_esports", AccountKeys.MICROSOFT to "grid_view")

/** The accounts the launcher keeps, the first of them in full. It only shows them: signing in and out is not drawn yet. Over the page it was opened from and gone with a press beside it. */
@Composable
fun ProfileCard(open: Boolean, worn: Look?, onDismiss: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val accounts = rememberScopedSource(AccountKeys.Accounts).valueOrNull().orEmpty()
    var chosen by remember { mutableIntStateOf(0) }
    val playing = chosen.coerceAtMost(accounts.lastIndex.coerceAtLeast(0))
    val player = accounts.getOrNull(playing)
    if (open) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } })
    AnimatedVisibility(
        open, modifier.padding(top = 100.dp, end = 20.dp),
        enter = scaleIn(motion.defaultSpatialSpec(), initialScale = 0.6f, transformOrigin = TransformOrigin(0.94f, 0f)) + fadeIn(motion.fastEffectsSpec()),
        exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.8f, transformOrigin = TransformOrigin(0.94f, 0f)) + fadeOut(motion.fastEffectsSpec()),
    ) {
        Surface(shape = RoundedCornerShape(36.dp), color = scheme.surfaceContainerHigh, shadowElevation = 12.dp, modifier = Modifier.width(420.dp).pointerInput(Unit) { detectTapGestures {} }) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    Surface(shape = MaterialShapes.Cookie9Sided.toShape(), color = scheme.primaryContainer, modifier = Modifier.size(104.dp)) {
                        if (worn != null) Face(worn, Modifier.fillMaxSize().padding(top = 14.dp))
                    }
                    Column {
                        Text(player?.name ?: Words["account.nobody"], style = MaterialTheme.typography.headlineMedium)
                        Text(Words["provider.${player?.providerKey ?: AccountKeys.OFFLINE}"], style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                    }
                }
                if (player?.providerKey == AccountKeys.SMARTYCRAFT) Surface(shape = RoundedCornerShape(24.dp), color = scheme.tertiaryContainer, contentColor = scheme.onTertiaryContainer) {
                    Row(Modifier.fillMaxWidth().padding(start = 20.dp, top = 14.dp, bottom = 14.dp, end = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Words["balance"], style = MaterialTheme.typography.labelLarge)
                            Text("%,d".format(player.balance).replace(',', ' '), style = MaterialTheme.typography.headlineMedium)
                        }
                        FilledTonalButton(
                            onClick = {}, shapes = ButtonDefaults.shapes(), modifier = Modifier.heightIn(min = 48.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = scheme.tertiary, contentColor = scheme.onTertiary),
                        ) { Text(Words["topup"], style = MaterialTheme.typography.titleSmall) }
                    }
                }
                if (accounts.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(Words["accounts"], Modifier.padding(start = 6.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall, color = scheme.onSurfaceVariant)
                    accounts.forEachIndexed { i, account ->
                        val here = i == playing
                        val top = if (i == 0) 20.dp else 6.dp
                        val bottom = if (i == accounts.lastIndex) 20.dp else 6.dp
                        Surface(
                            onClick = { chosen = i },
                            shape = if (here) RoundedCornerShape(20.dp) else RoundedCornerShape(top, top, bottom, bottom),
                            color = if (here) scheme.secondaryContainer else scheme.surfaceContainerHighest,
                        ) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                Icon(ICONS[account.providerKey] ?: "wifi_off", fill = here)
                                Column(Modifier.weight(1f)) {
                                    Text(account.name, style = MaterialTheme.typography.titleMedium)
                                    Text(Words["provider.${account.providerKey}"], style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                                }
                                if (here) Icon("check_circle", tint = scheme.primary)
                            }
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = {}, shapes = ButtonDefaults.shapes()) { Icon("person_add", 20.dp); Text(Words["account.add"], Modifier.padding(start = 8.dp)) }
                    if (player != null) TextButton(onClick = {}, shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.textButtonColors(contentColor = scheme.error)) {
                        Icon("logout", 20.dp); Text(Words["signout"], Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
    }
}
