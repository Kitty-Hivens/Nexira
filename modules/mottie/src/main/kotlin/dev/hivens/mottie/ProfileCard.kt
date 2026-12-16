@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package dev.hivens.mottie

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.AccountRemoval
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.FaceChoice
import dev.hivens.accounts.api.RemovalOutcome
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import java.util.UUID

private val ICONS = mapOf(AccountKeys.SMARTYCRAFT to "sports_esports", AccountKeys.MICROSOFT to "grid_view")

/** How leaving an account goes: the last one takes everything with it, and any other leaves the launcher to the rest. */
internal fun isLast(session: SessionView, accounts: List<AccountView>): Boolean = accounts.none { it.providerKey != session.providerKey }

/** What the person is being asked before anything is let go of. */
private enum class Leaving { One, All }

/**
 * Who is playing, the accounts the launcher keeps, and signing in to another. Over the page it was opened from and gone
 * with a press beside it.
 */
@Composable
fun ProfileCard(open: Boolean, worn: Look?, onDismiss: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    if (open) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } })
    // Read here and not inside the card, so that the stored account is signed in with the launcher and not with the card.
    val state = rememberScopedSource(AccountKeys.Session).valueOrNull()
    AnimatedVisibility(
        open, modifier.padding(top = 100.dp, end = 20.dp),
        enter = scaleIn(motion.defaultSpatialSpec(), initialScale = 0.6f, transformOrigin = TransformOrigin(0.94f, 0f)) + fadeIn(motion.fastEffectsSpec()),
        exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.8f, transformOrigin = TransformOrigin(0.94f, 0f)) + fadeOut(motion.fastEffectsSpec()),
    ) {
        Surface(shape = RoundedCornerShape(36.dp), color = scheme.surfaceContainerHigh, shadowElevation = 12.dp, modifier = Modifier.width(420.dp).pointerInput(Unit) { detectTapGestures {} }) {
            Column(
                Modifier.animateContentSize(motion.defaultSpatialSpec()).verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val accounts = rememberScopedSource(AccountKeys.Accounts).valueOrNull()
                var adding by remember { mutableStateOf(false) }
                val nobody = state == SessionState.SignedOut && accounts?.isEmpty() == true
                if (adding || nobody) SignIn(onDone = { adding = false }, onBack = { adding = false }.takeIf { !nobody })
                else Playing((state as? SessionState.SignedIn)?.session, accounts.orEmpty(), worn, onAdd = { adding = true })
                Troubles.standing.collectAsState().value.forEach { Trouble(Words["trouble.$it"]) }
            }
        }
    }
}

@Composable
private fun Playing(session: SessionView?, accounts: List<AccountView>, worn: Look?, onAdd: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val setFace = rememberScopedCommand(AccountKeys.SetFace)
    val player = accounts.find { it.providerKey == session?.providerKey }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Surface(shape = MaterialShapes.Cookie9Sided.toShape(), color = scheme.primaryContainer, modifier = Modifier.size(104.dp)) {
            if (worn != null) Face(worn, Modifier.fillMaxSize().padding(top = 14.dp))
        }
        Column {
            Text(session?.name ?: Words["account.nobody"], style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (session != null) Text(Words["provider.${session.providerKey}"], style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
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
            val here = account.providerKey == session?.providerKey
            val top = if (i == 0) 20.dp else 6.dp
            val bottom = if (i == accounts.lastIndex) 20.dp else 6.dp
            Surface(
                onClick = { if (!here) setFace?.invoke(FaceChoice(account.providerKey)) },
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
        TextButton(onClick = onAdd, shapes = ButtonDefaults.shapes()) { Icon("person_add", 20.dp); Text(Words["account.add"], Modifier.padding(start = 8.dp)) }
        if (session != null) Leave(session, accounts)
    }
}

/** Leaving the account that is playing, asked first. */
@Composable
private fun Leave(session: SessionView, accounts: List<AccountView>) {
    val remove = rememberScopedCommand(AccountKeys.RemoveAccount)
    val signOut = rememberScopedCommand(AccountKeys.SignOut)
    var asking by remember { mutableStateOf<Leaving?>(null) }
    var ticket by remember { mutableStateOf<String?>(null) }
    val removed = rememberScopedSource(AccountKeys.Removals).valueOrNull().orEmpty().values.find { it.ticket == ticket }?.outcome
    // Nobody is left who could front the launcher, which is the question the last account gets, asked a step later.
    LaunchedEffect(removed) { if (removed == RemovalOutcome.NoFaceLeft) asking = Leaving.All }
    TextButton(
        onClick = { asking = if (isLast(session, accounts)) Leaving.All else Leaving.One }, enabled = removed != RemovalOutcome.Removing,
        shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) { Icon("logout", 20.dp); Text(Words["signout"], Modifier.padding(start = 8.dp)) }
    val leaving = asking ?: return
    AlertDialog(
        onDismissRequest = { asking = null },
        title = { Text(Words["signout.title"]) },
        text = { Text("${session.name}, ${Words["provider.${session.providerKey}"]}. ${Words[if (leaving == Leaving.All) "signout.all" else "signout.one"]}") },
        confirmButton = {
            TextButton(
                onClick = {
                    asking = null
                    if (leaving == Leaving.All) signOut?.invoke(Unit)
                    else UUID.randomUUID().toString().let { ticket = it; remove?.invoke(AccountRemoval(session.providerKey, it)) }
                },
                shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
            ) { Text(Words["signout"]) }
        },
        dismissButton = { TextButton(onClick = { asking = null }, shapes = ButtonDefaults.shapes()) { Text(Words["cancel"]) } },
    )
}
