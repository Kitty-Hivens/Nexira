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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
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
import dev.hivens.accounts.api.AccountRef
import dev.hivens.accounts.api.AccountRemoval
import dev.hivens.accounts.api.AccountView
import dev.hivens.accounts.api.RemovalOutcome
import dev.hivens.accounts.api.SessionView
import dev.hivens.notices.api.NoticesKeys
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import java.util.UUID

/** What the person is being asked before anything is let go of. */
private enum class Leaving { One, All }

/**
 * Who is playing, the accounts the launcher keeps, and signing in to another. Over the page it was opened from and gone
 * with a press beside it.
 */
@Composable
fun ProfileCard(open: Boolean, players: Players, onDismiss: () -> Unit, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    if (open) Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } })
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
                var adding by remember { mutableStateOf(false) }
                if (adding || players.nobody) SignIn(onDone = { adding = false }, onBack = { adding = false }.takeIf { !players.nobody })
                else Playing(players, onAdd = { adding = true })
                rememberScopedSource(NoticesKeys.Board).valueOrNull()?.groups?.collectAsState()?.value.orEmpty().forEach { Trouble(it.latest.title) }
            }
        }
    }
}

/** Who is playing and as whom else they could. What only one provider has, a balance or a clan, is no part of it. */
@Composable
private fun Playing(players: Players, onAdd: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val session = players.session
    val playAs = rememberScopedCommand(AccountKeys.PlayAs)
    val offered = rememberScopedSource(AccountKeys.Providers).valueOrNull()
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Surface(shape = MaterialShapes.Cookie9Sided.toShape(), color = scheme.primaryContainer, modifier = Modifier.size(104.dp)) {
            Portrait(players.face(players.playing), Modifier.padding(top = 14.dp), 52.dp)
        }
        Column {
            Text(session?.name ?: Words["account.nobody"], style = MaterialTheme.typography.headlineMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (session != null) Text(serviceOf(session.providerKey), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
        }
    }
    if (players.accounts.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(Words["accounts"], Modifier.padding(start = 6.dp, bottom = 6.dp), style = MaterialTheme.typography.titleSmall, color = scheme.onSurfaceVariant)
        players.accounts.forEachIndexed { i, account ->
            val here = account == players.playing
            val absent = offered != null && offered.none { it.key == account.providerKey }
            val top = if (i == 0) 20.dp else 6.dp
            val bottom = if (i == players.accounts.lastIndex) 20.dp else 6.dp
            Surface(
                onClick = { if (!here) playAs?.invoke(AccountRef(account.providerKey, account.accountId)) }, enabled = !absent,
                shape = if (here) RoundedCornerShape(20.dp) else RoundedCornerShape(top, top, bottom, bottom),
                color = if (here) scheme.secondaryContainer else scheme.surfaceContainerHighest,
            ) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Surface(shape = CircleShape, color = scheme.surfaceContainerLow, modifier = Modifier.size(46.dp)) {
                        Portrait(players.face(account), Modifier.padding(top = 5.dp), 24.dp)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(account.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            if (absent) "${account.providerKey}, ${Words["account.absent"]}" else serviceOf(account.providerKey),
                            style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant,
                        )
                    }
                    if (here) Icon("check_circle", tint = scheme.primary)
                    if (players.leftBehind(account, offered)) Forget(account)
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = onAdd, shapes = ButtonDefaults.shapes()) { Icon("person_add", 20.dp); Text(Words["account.add"], Modifier.padding(start = 8.dp)) }
        if (session != null) Leave(session, last = isLast(session, players.accounts))
    }
}

/** Whether leaving [session] leaves nobody: it goes by the account and not by its provider, which may have others. */
internal fun isLast(session: SessionView, accounts: List<AccountView>): Boolean = accounts.all { it.isOf(session) }

/** Letting go of an account whose provider this build does not have, asked first. Whoever is playing plays on. */
@Composable
private fun Forget(account: AccountView) {
    val remove = rememberScopedCommand(AccountKeys.RemoveAccount) ?: return
    var asking by remember(account.accountId) { mutableStateOf(false) }
    IconButton(onClick = { asking = true }, shapes = IconButtonDefaults.shapes()) { Icon("person_remove") }
    if (asking) Ask(
        "person_remove", Words["forget.title"], Words["forget.yes"], line = "${account.name}, ${account.providerKey}. ${Words["forget.line"]}",
        onNo = { asking = false },
        onYes = {
            asking = false
            remove(AccountRemoval(account.providerKey, UUID.randomUUID().toString()))
        },
    )
}

/** Leaving the account that is playing, asked first. */
@Composable
private fun Leave(session: SessionView, last: Boolean) {
    val remove = rememberScopedCommand(AccountKeys.RemoveAccount)
    val signOut = rememberScopedCommand(AccountKeys.SignOut)
    var asking by remember { mutableStateOf<Leaving?>(null) }
    var ticket by remember { mutableStateOf<String?>(null) }
    val removed = rememberScopedSource(AccountKeys.Removals).valueOrNull().orEmpty().values.find { it.ticket == ticket }?.outcome
    // Nobody is left who could front the launcher, which is the question the last account gets, asked a step later.
    LaunchedEffect(removed) { if (removed == RemovalOutcome.NoFaceLeft) asking = Leaving.All }
    TextButton(
        onClick = { asking = if (last) Leaving.All else Leaving.One }, enabled = removed != RemovalOutcome.Removing,
        shapes = ButtonDefaults.shapes(), colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
    ) { Icon("person_remove", 20.dp); Text(Words["signout"], Modifier.padding(start = 8.dp)) }
    val leaving = asking ?: return
    val service = serviceOf(session.providerKey)
    Ask(
        "person_remove", Words["signout.title"], Words["signout.yes"],
        line = "${session.name}, $service. ${Words[if (leaving == Leaving.All) "signout.all" else "signout.one"]}",
        onNo = { asking = null },
        onYes = {
            asking = null
            if (leaving == Leaving.All) signOut?.invoke(Unit)
            else UUID.randomUUID().toString().let { ticket = it; remove?.invoke(AccountRemoval(session.providerKey, it)) }
        },
    )
}
