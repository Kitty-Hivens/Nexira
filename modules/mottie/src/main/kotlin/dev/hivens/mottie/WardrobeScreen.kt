package dev.hivens.mottie

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.filedialog.api.FileDialog
import dev.hivens.filedialog.api.FileDialogs
import dev.hivens.filedialog.api.FileFilter
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.wardrobe.api.AddLook
import dev.hivens.wardrobe.api.CapeStanding
import dev.hivens.wardrobe.api.LookKind
import dev.hivens.wardrobe.api.RenameLook
import dev.hivens.wardrobe.api.WardrobeKeys
import dev.hivens.wardrobe.api.WearLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * The wardrobe: a stage with the figure in full height, and beside it the shelves it is dressed from.
 *
 * A press on a shelf puts the look on the figure and nothing else. Wearing it, which is what reaches the server, is the
 * one large button on the stage, so looking through the shelves changes nothing for anybody.
 */
@Composable
fun WardrobeScreen(looks: Looks, modifier: Modifier) {
    var capes by remember { mutableStateOf(false) }
    // Null is what is worn, whatever that comes to be.
    var skinId by remember { mutableStateOf<String?>(null) }
    var capeId by remember { mutableStateOf<String?>(null) }
    // Somebody else is playing, so what was being tried on is not theirs.
    LaunchedEffect(looks.account) { skinId = null; capeId = null }
    val skin = looks.skins.find { it.id == skinId } ?: looks.wornSkin ?: looks.fallback ?: return
    val cape = looks.capes.find { it.id == capeId } ?: looks.wornCape ?: looks.capes.firstOrNull().takeIf { capes }
    // The service gives the capes itself: one is chosen or taken off, and none is brought.
    val given = looks.capeStanding == CapeStanding.Given
    val takeOff = rememberScopedCommand(WardrobeKeys.TakeOffCape)
    val signedOut = rememberScopedSource(AccountKeys.Session).valueOrNull() == SessionState.SignedOut
    val service = looks.account?.let { Words["provider.${it.provider}"] }.orEmpty()
    val chosen = if (capes) cape else skin
    val wornHere = if (capes) looks.wornCape else looks.wornSkin

    val wear = rememberScopedCommand(WardrobeKeys.Wear)
    val add = rememberScopedCommand(WardrobeKeys.Add)
    val rename = rememberScopedCommand(WardrobeKeys.Rename)
    val remove = rememberScopedCommand(WardrobeKeys.Remove)

    val wearing = rememberScopedSource(WardrobeKeys.Wearing).valueOrNull()
    val failed = (wearing?.status as? SkinUploadStatus.Failed)?.takeIf { wearing.lookId == chosen?.id || wearing.lookId.isEmpty() }

    val scope = rememberCoroutineScope()
    var ticket by remember { mutableStateOf<String?>(null) }
    val added = rememberScopedSource(WardrobeKeys.Added).valueOrNull()?.takeIf { it.ticket == ticket }
    LaunchedEffect(added) {
        added?.lookId?.let { if (capes) capeId = it else skinId = it }
    }
    fun pick() {
        val dialogs = FileDialogs.found ?: return
        scope.launch {
            val file = dialogs.openFiles(FileDialog(filters = listOf(FileFilter("PNG", listOf("png"))))).firstOrNull() ?: return@launch
            val png = withContext(Dispatchers.IO) { runCatching { file.open().use { it.readBytes() } }.getOrNull() } ?: return@launch
            ticket = UUID.randomUUID().toString()
            add?.invoke(AddLook(png, file.name.substringBeforeLast('.'), if (capes) LookKind.Cape else LookKind.Skin, ticket.orEmpty()))
        }
    }

    val trouble = when {
        added?.refusal != null -> Words["refused.${added.refusal}"]
        failed != null -> listOfNotNull("$service ${Words["failed.${failed.code}"]}", failed.detail?.takeIf { it.isNotBlank() }).joinToString(": ")
        looks.account == null && signedOut -> Words["wear.nobody"]
        else -> null
    }
    val stage: @Composable (Modifier) -> Unit = { m ->
        Stage(
            look = skin, cape = cape, chosen = chosen, at = looks.skins.indexOf(skin), fromBehind = capes && cape != null,
            worn = chosen != null && chosen.id == wornHere?.id, dressing = wearing?.status == SkinUploadStatus.Uploading,
            canWear = looks.account != null && chosen != null, trouble = trouble,
            onTakeOff = { val _ = takeOff?.invoke(Unit) }.takeIf { capes && given },
            onWear = { chosen?.let { wear?.invoke(WearLook(it.id)) } },
            onRename = { name -> chosen?.let { rename?.invoke(RenameLook(it.id, name)) } },
            onRemove = { chosen?.let { remove?.invoke(it.id) } },
            modifier = m,
        )
    }
    val shelves: @Composable (Modifier) -> Unit = { m ->
        Shelves(looks, capes, skin, cape, onTab = { capes = it }, onSkin = { skinId = it.id }, onCape = { capeId = it.id }, onAdd = ::pick, modifier = m)
    }

    BoxWithConstraints(modifier) {
        if (maxWidth < STACKED_BELOW) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                stage(Modifier.fillMaxWidth().height(this@BoxWithConstraints.maxHeight * 0.52f))
                shelves(Modifier.fillMaxWidth().weight(1f))
            }
        } else {
            // The stage is as wide as a figure of this height wants, and the shelves have the rest: on a wide window
            // more skins stand side by side, and nothing is stretched to reach an edge.
            val stageWidth = (maxHeight * 0.74f).coerceIn(360.dp, maxWidth * 0.46f)
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
                stage(Modifier.width(stageWidth).fillMaxHeight())
                shelves(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

private val STACKED_BELOW = 860.dp
