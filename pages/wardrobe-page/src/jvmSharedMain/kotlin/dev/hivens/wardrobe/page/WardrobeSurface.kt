package dev.hivens.wardrobe.page

import dev.hivens.ui.nx.FloatingRoom
import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.hivens.accounts.api.AccountKeys
import dev.hivens.accounts.api.SessionState
import dev.hivens.accounts.api.SessionView
import dev.hivens.history.api.HistoryKeys
import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.i18n.api.Strings
import dev.hivens.ui.nx.DestructiveConfirmDialog
import dev.hivens.i18n.api.strings
import dev.hivens.ui.nx.NxButton
import dev.hivens.ui.nx.NxButtonStyle
import dev.hivens.ui.nx.NxChoiceChip
import dev.hivens.ui.nx.NxSectionHeader
import dev.hivens.ui.nx.NxTooltip
import dev.hivens.ui.press.IconButton
import dev.hivens.ui.press.clickable
import dev.hivens.ui.surface.NxSurface
import dev.hivens.ui.surface.SurfaceKind
import dev.hivens.ui.icons.NxIcon
import dev.hivens.ui.icons.Symbol
import dev.hivens.ui.layers.layerTrigger
import dev.hivens.ui.skin3d.Cycles
import dev.hivens.ui.skin3d.PoseSource
import dev.hivens.ui.skin3d.Poses
import dev.hivens.ui.skin3d.SkinFraming
import dev.hivens.ui.skin3d.asSource
import dev.hivens.ui.skin3d.layered
import dev.hivens.ui.skin3d.rememberSkinViewState
import dev.hivens.wardrobe.api.AddLook
import dev.hivens.wardrobe.api.AddedView
import dev.hivens.wardrobe.api.CapeStanding
import dev.hivens.wardrobe.api.LookKind
import dev.hivens.wardrobe.api.PlayerRef
import dev.hivens.wardrobe.api.WardrobeKeys
import dev.hivens.wardrobe.api.WardrobeView
import dev.hivens.wardrobe.api.WearLook
import dev.hivens.filepicker.api.FileRequest
import dev.hivens.filepicker.api.FilePickerKeys
import dev.hivens.filepicker.api.pickFiles
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

// Caption strip under every card. Fixed so a card with a delete button (an
// IconButton is taller than a bare label) lines up with the "+" import tile and
// the read-only defaults -- the grid does not equalize row heights on its own.
private val CardCaptionHeight = 24.dp

// The page as the pages draw it, for the session the launcher is signed in as. Not removable, which keeps it out of the
// palette, and with no arrival of its own, since the page that holds it arrives.
@Widget(id = "screen.wardrobe", enter = "none", removable = false)
@Composable
fun WardrobeScreenWidget() {
    val session = (rememberScopedSource(AccountKeys.Session).valueOrNull() as? SessionState.SignedIn)?.session
    WardrobeSurface(session = session, onBack = rememberScopedAction(HistoryKeys.Back) ?: {})
}

// Wardrobe screen -- the skins workspace. Left: the live 3D preview (the picked
// library skin, else the current applied look). Right: the local library --
// import a PNG, pick one to preview, put it on the account, or delete it.
@Composable
fun WardrobeSurface(session: SessionView?, onBack: () -> Unit) {
    val s = strings(WardrobePageModule.ID)
    // The window frame carries the visible back arrow, so the screen draws none.
    // Automation has no frame to click, and without this the wardrobe was the one
    // screen a driver could enter and not leave.

    // Null until the skins were first read off the disk, which is a moment.
    val wardrobe = rememberScopedSource(WardrobeKeys.Wardrobe).valueOrNull() ?: return

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        // Title lives in the top-bar breadcrumb now -- no in-screen duplicate.
        NxSurface(SurfaceKind.Panel, modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (session == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    NxText(s.text("wardrobeSignedOut"), style = NxType.bodyMedium, color = NxInk.quiet)
                }
            } else {
                Wardrobe(session, wardrobe)
            }
        }
    }
}

/**
 * Whether the cape block (import tile, cards, apply) renders at all. Only a POSITIVE finding hides
 * it: no account to apply it to, or an account whose own service says the cape is not permitted and
 * that wears none. Unknown fails open with the hint, since a cape offered wrongly costs one refused
 * upload while one hidden wrongly leaves somebody entitled to it with nothing to read.
 *
 * An account that may not set a cape and still [wearing] one sees it, with nothing to bring or put
 * on: a service can leave a cape on an account after taking the right to set one away.
 *
 * Why it is permitted is not asked here. The service that holds the account decides that, for
 * reasons that are its own to know.
 */
internal fun capeSectionVisible(hasAccount: Boolean, cape: CapeStanding, given: Int = 0, wearing: Boolean = false): Boolean = when {
    !hasAccount -> false
    cape == CapeStanding.Refused -> wearing
    // Given by the service: there is something to show where the account was given one, and nothing to bring.
    cape == CapeStanding.Given -> given > 0
    else -> true
}

// The wardrobe's pose presets for the preview model, in chip order.
private enum class WardrobePose { Stand, Wave, Sit, FaceCover, Walk }

private fun WardrobePose.source(): PoseSource = when (this) {
    // Standing breathes -- the same idle the profile hero plays.
    WardrobePose.Stand -> Cycles.idle()
    WardrobePose.Wave -> layered(Poses.Wave.asSource(), Cycles.handWave())
    WardrobePose.Sit -> Poses.Sit.asSource()
    WardrobePose.FaceCover -> Poses.FaceCover.asSource()
    WardrobePose.Walk -> Cycles.walk()
}

private fun WardrobePose.label(s: Strings): String = when (this) {
    WardrobePose.Stand -> s.text("wardrobePoseStand")
    WardrobePose.Wave -> s.text("wardrobePoseWave")
    WardrobePose.Sit -> s.text("wardrobePoseSit")
    WardrobePose.FaceCover -> s.text("wardrobePoseFaceCover")
    WardrobePose.Walk -> s.text("wardrobePoseWalk")
}

@Composable
private fun Wardrobe(session: SessionView, wardrobe: WardrobeView) {
    val s = strings(WardrobePageModule.ID)
    val scope = rememberCoroutineScope()
    val pick = rememberScopedCommand(FilePickerKeys.Pick)
    val wear = rememberScopedCommand(WardrobeKeys.Wear)
    val takeOff = rememberScopedCommand(WardrobeKeys.TakeOffCape)
    val add = rememberScopedCommand(WardrobeKeys.Add)
    val remove = rememberScopedCommand(WardrobeKeys.Remove)

    // A skin of the person's own or one of the game's, and a cape, each by its id.
    var selectedId by remember { mutableStateOf<String?>(null) }
    var selectedCapeId by remember { mutableStateOf<String?>(null) }

    // What is at a look's path never changes while it has its id, so each is decoded once.
    val bitmaps = remember { mutableStateMapOf<String, ImageBitmap>() }
    LaunchedEffect(wardrobe) {
        for (look in wardrobe.skins + wardrobe.capes + wardrobe.standard) {
            if (look.id !in bitmaps) bitmaps[look.id] = readPicture(look.texture) ?: continue
        }
    }
    val selectedBitmap = selectedId?.let { bitmaps[it] }

    // A card's whole surface selects and the trash sits inside it, so a near-miss
    // used to be the last thing that happened to an imported file: delete went
    // straight to the library with no confirm and nothing to undo it with.
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    pendingDelete?.let { id ->
        DestructiveConfirmDialog(
            title        = s.text("wardrobeDeleteTitle"),
            body         = s.text("wardrobeDeleteBody"),
            confirmLabel = s.text("editorDelete"),
            dismissLabel = s.text("editorCancel"),
            onConfirm    = {
                remove?.invoke(id)
                if (selectedId == id) selectedId = null
                if (selectedCapeId == id) selectedCapeId = null
            },
            onDismiss    = { pendingDelete = null },
        )
    }
    val showCapes = capeSectionVisible(wardrobe.account != null, wardrobe.capeStanding, wardrobe.capes.size, wearing = wardrobe.wornCape != null)
    // Shown and not changed: what is worn is there to look at, and the service would refuse anything else.
    val changesCape = showCapes && wardrobe.capeStanding != CapeStanding.Refused

    // The import this page asked for last, and the look it became, selected once it is there.
    var ticket by remember { mutableStateOf<String?>(null) }
    val added = rememberScopedSource(WardrobeKeys.Added).valueOrNull()?.takeIf { it.ticket == ticket }
    LaunchedEffect(added) {
        val id = added?.lookId ?: return@LaunchedEffect
        if (wardrobe.look(id)?.kind == LookKind.Cape) selectedCapeId = id else selectedId = id
    }
    fun importInto(kind: LookKind) {
        val pick = pick ?: return
        scope.launch {
            val picked = pickFiles(pick, FileRequest(extensions = listOf("png"))).getOrNull()?.firstOrNull() ?: return@launch
            val bytes = withContext(Dispatchers.IO) { runCatching { picked.openStream().use { it.readBytes() } }.getOrNull() } ?: return@launch
            ticket = UUID.randomUUID().toString()
            add?.invoke(AddLook(bytes, File(picked.name).nameWithoutExtension, kind, ticket.orEmpty()))
        }
    }

    val wearing = rememberScopedSource(WardrobeKeys.Wearing).valueOrNull()
    val busy = wearing?.status == SkinUploadStatus.Uploading
    val error = when {
        added?.refusal != null -> s.text("profileUploadError", refusalText(s, added.refusal.orEmpty()))
        else -> (wearing?.status as? SkinUploadStatus.Failed)?.let { s.text("profileUploadError", uploadFailureText(s, it)) }
    }

    // The preview wears the picked cape (else the active one), so a cape can
    // be inspected on the model before applying. Follows the capability gate:
    // no cape UI, no cape on the model.
    val previewCape = if (showCapes) (selectedCapeId ?: wardrobe.wornCape)?.let { bitmaps[it] } else null

    // One hoisted view state so a picked pose survives switching skins, and
    // one selected chip driving it. The preview opens on the breathing idle
    // (Stand's animation) and does NOT turntable -- poses are the point now;
    // drag still orbits for inspection.
    val previewState = rememberSkinViewState(initialAnimation = Cycles.idle())
    var pose by remember { mutableStateOf(WardrobePose.Stand) }

    // The two panes are laid out by the room the surface has: side by side, or the preview
    // above the grid on a window too narrow to give each its width.
    val previewPane: @Composable (Modifier) -> Unit = { paneModifier ->
        // Preview column: the picked library skin (else the current applied
        // look) with the pose chips under it.
        Column(paneModifier) {
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                val bmp = selectedBitmap
                if (bmp != null) {
                    NxSkinView(bmp, Modifier.fillMaxSize(), interactive = true, autoSpin = false, cape = previewCape, state = previewState)
                } else {
                    // The look an apply here would change, which is that of whoever is playing.
                    SkinHero(wardrobe.account ?: PlayerRef(session.name, session.providerKey, session.uuid), Modifier.fillMaxSize(), interactive = true, autoSpin = false, cape = previewCape, state = previewState)
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            ) {
                WardrobePose.entries.forEach { p ->
                    NxChoiceChip(label = p.label(s), selected = pose == p) {
                        pose = p
                        previewState.play(p.source())
                    }
                }
            }
        }
    }

    val gridPane: @Composable (Modifier) -> Unit = { paneModifier ->
        Column(paneModifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // Constant-height action strip: the apply buttons, the busy
            // spinner and the error line all live INSIDE it, so neither
            // picking a skin nor a failed upload shifts the grid below.
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.CenterStart) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (wardrobe.account != null) {
                        selectedId?.let { id ->
                            val worn = id == wardrobe.wornSkin
                            NxButton(
                                label = s.text(if (worn) "wardrobeWorn" else "wardrobeApply"),
                                onClick = { wear?.invoke(WearLook(id)) },
                                style = NxButtonStyle.Primary,
                                enabled = !busy && !worn,
                            )
                        }
                        if (changesCape) {
                            selectedCapeId?.let { id ->
                                val given = wardrobe.capeStanding == CapeStanding.Given
                                val worn = id == wardrobe.wornCape
                                // One the service gave can be taken off, one of the person's own only changed for another.
                                val takesOff = given && worn
                                val label = when {
                                    takesOff -> "wardrobeTakeOffCape"
                                    worn -> "wardrobeCapeWorn"
                                    given -> "wardrobeWearCape"
                                    else -> "wardrobeApplyCape"
                                }
                                NxButton(
                                    label = s.text(label),
                                    onClick = { if (takesOff) takeOff?.invoke(Unit) else wear?.invoke(WearLook(id)) },
                                    style = NxButtonStyle.Secondary,
                                    enabled = !busy && (takesOff || !worn),
                                )
                            }
                        }
                    }
                    if (busy) {
                        NxSpinner(
                            color = NxColor.lead(),
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    error?.let {
                        NxText(
                            text = it,
                            style = NxType.bodySmall,
                            color = NxColor.status(Status.Error),
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                    }
                }
            }

            // One grid, two sections (Modrinth shape). The "+" tile leads each, so a
            // section is never truly empty -- it doubles as the import prompt.
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 96.dp),
                contentPadding = PaddingValues(bottom = FloatingRoom),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "skins-h", span = { GridItemSpan(maxLineSpan) }) {
                    NxSectionHeader(s.text("wardrobeSaved"), muted = true, modifier = Modifier.padding(top = 4.dp))
                }
                item(key = "add-skin") { AddTile(onClick = { importInto(LookKind.Skin) }) }
                items(wardrobe.skins, key = { it.id }) { entry ->
                    SkinCard(
                        bitmap = bitmaps[entry.id],
                        name = entry.name,
                        selected = entry.id == selectedId,
                        isActive = entry.id == wardrobe.wornSkin,
                        onClick = { selectedId = entry.id },
                        onDelete = { pendingDelete = entry.id },
                    )
                }

                // The cape block renders only when the account could actually
                // set one (capability gate above); the clan hint stays for the
                // fail-open Unknown case.
                if (showCapes) {
                    item(key = "capes-h", span = { GridItemSpan(maxLineSpan) }) {
                        NxSectionHeader(s.text("wardrobeCapes"), muted = true, modifier = Modifier.padding(top = 4.dp))
                    }
                    if (wardrobe.capeStanding != CapeStanding.Given) item(key = "capes-hint", span = { GridItemSpan(maxLineSpan) }) {
                        NxText(
                            s.text("wardrobeCapeClanHint"),
                            style = NxType.bodySmall,
                            color = NxInk.quiet,
                        )
                    }
                    if (changesCape && wardrobe.capeStanding != CapeStanding.Given) item(key = "add-cape") { AddTile(onClick = { importInto(LookKind.Cape) }) }
                    items(wardrobe.capes, key = { it.id }) { entry ->
                        CapeCard(
                            bitmap = bitmaps[entry.id],
                            name = entry.name,
                            selected = entry.id == selectedCapeId,
                            isActive = entry.id == wardrobe.wornCape,
                            onClick = { selectedCapeId = entry.id },
                            // One the service gave is not the person's to delete.
                            onDelete = if (entry.standard) null else ({ pendingDelete = entry.id }),
                        )
                    }
                }

                // Mojang's default skins, read from a provisioned client jar (never
                // bundled). Read-only -- pick to preview / apply, no delete.
                if (wardrobe.standard.isNotEmpty()) {
                    item(key = "defaults-h", span = { GridItemSpan(maxLineSpan) }) {
                        NxSectionHeader(s.text("wardrobeDefaults"), muted = true, modifier = Modifier.padding(top = 4.dp))
                    }
                    items(wardrobe.standard, key = { it.id }) { def ->
                        SkinCard(
                            bitmap = bitmaps[def.id],
                            name = def.name,
                            selected = def.id == selectedId,
                            isActive = def.id == wardrobe.wornSkin,
                            onClick = { selectedId = def.id },
                            onDelete = null,
                        )
                    }
                }
            }
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().padding(20.dp)) {
        if (maxWidth < STACK_BELOW) {
            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                previewPane(Modifier.fillMaxWidth().height(PREVIEW_HEIGHT_STACKED))
                gridPane(Modifier.weight(1f).fillMaxWidth())
            }
        } else {
            Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                previewPane(Modifier.width(260.dp).fillMaxHeight())
                gridPane(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

/** Under this width the preview sits above the grid instead of beside it. */
private val STACK_BELOW = 560.dp
private val PREVIEW_HEIGHT_STACKED = 340.dp

@Composable
private fun SkinCard(
    bitmap: ImageBitmap?,
    name: String,
    selected: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val s = strings(WardrobePageModule.ID)
    NxSurface(
        kind          = SurfaceKind.Card,
        // The ring is the surface's own edge, which is stroked outside its clip: a
        // stroke is centred on the outline, so drawing it inside the clip left a
        // half-width ring the corner antialiasing then ate.
        borderWidthDp = if (selected) 2f else null,
        borderColor   = if (selected) NxColor.lead() else null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
                if (bitmap != null) {
                    NxSkinView(bitmap, Modifier.fillMaxSize(), interactive = false, autoSpin = false, framing = SkinFraming.Bust, kept = true)
                }
                // Active marker -- the most-recently-applied skin (library = history).
                if (isActive) {
                    Symbol(
                        NxIcon.CheckCircle, null,
                        tint = NxColor.status(Status.Success),
                        size = 16.dp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(2.dp),
                    )
                }
            }
            Row(Modifier.height(CardCaptionHeight), verticalAlignment = Alignment.CenterVertically) {
                CardCaption(name, Modifier.weight(1f, fill = false))
                // Default skins are read-only (not library entries), so no delete.
                onDelete?.let { del ->
                    IconButton(onClick = del, modifier = Modifier.size(24.dp).layerTrigger()) {
                        Symbol(NxIcon.Delete, s.text("accountRemove"), tint = NxInk.quiet, size = 16.dp)
                    }
                }
            }
        }
    }
}

// Card caption that reveals the full name on hover, but only when the label
// is actually cut -- an untruncated caption has nothing to add.
@Composable
private fun CardCaption(name: String, modifier: Modifier = Modifier) {
    var truncated by remember { mutableStateOf(false) }
    NxTooltip(text = name, enabled = truncated, modifier = modifier) {
        NxText(
            text = name,
            style = NxType.labelSmall,
            color = NxInk.main,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            onTextLayout = { truncated = it.hasVisualOverflow },
        )
    }
}

// The "+" tile that opens the PNG import; shaped like a skin card so the grid reads
// as one strip (Modrinth's "Add a skin").
@Composable
private fun AddTile(onClick: () -> Unit) {
    val s = strings(WardrobePageModule.ID)
    NxSurface(SurfaceKind.Card) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                Symbol(NxIcon.Add, s.text("wardrobeUpload"), tint = NxColor.lead(), size = 32.dp)
            }
            Box(Modifier.height(CardCaptionHeight), contentAlignment = Alignment.Center) {
                NxText(s.text("wardrobeUpload"), style = NxType.labelSmall, color = NxInk.quiet, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CapeCard(
    bitmap: ImageBitmap?,
    name: String,
    selected: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val s = strings(WardrobePageModule.ID)
    NxSurface(
        kind          = SurfaceKind.Card,
        // The ring is the surface's own edge, which is stroked outside its clip: a
        // stroke is centred on the outline, so drawing it inside the clip left a
        // half-width ring the corner antialiasing then ate.
        borderWidthDp = if (selected) 2f else null,
        borderColor   = if (selected) NxColor.lead() else null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
                if (bitmap != null) CapeThumbnail(bitmap, Modifier.fillMaxHeight().aspectRatio(10f / 16f))
                if (isActive) {
                    Symbol(
                        NxIcon.CheckCircle, null,
                        tint = NxColor.status(Status.Success),
                        size = 16.dp,
                        modifier = Modifier.align(Alignment.TopEnd).padding(2.dp),
                    )
                }
            }
            Row(Modifier.height(CardCaptionHeight), verticalAlignment = Alignment.CenterVertically) {
                CardCaption(name, Modifier.weight(1f, fill = false))
                onDelete?.let { del ->
                    IconButton(onClick = del, modifier = Modifier.size(24.dp).layerTrigger()) {
                        Symbol(NxIcon.Delete, s.text("accountRemove"), tint = NxInk.quiet, size = 16.dp)
                    }
                }
            }
        }
    }
}

// The cape's front face -- (1,1) size 10x16 on a 64x32 cape, scaled by the HD
// multiple, nearest-neighbour. Legacy 22x17 capes share the (1,1) front origin.
@Composable
private fun CapeThumbnail(cape: ImageBitmap, modifier: Modifier) {
    Canvas(modifier) {
        val k = (cape.width / 64f).coerceAtLeast(1f)
        drawImage(
            cape,
            srcOffset = IntOffset((1 * k).toInt(), (1 * k).toInt()),
            srcSize = IntSize((10 * k).toInt(), (16 * k).toInt()),
            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
            filterQuality = FilterQuality.None,
        )
    }
}

/** Why a picture was not taken into the wardrobe. */
private fun refusalText(s: Strings, refusal: String): String = when (refusal) {
    AddedView.NOT_A_PICTURE -> s.text("uploadFailedWrongFormat")
    AddedView.WRONG_SIZE -> s.text("uploadFailedWrongSize")
    else -> s.text("uploadFailedUnreadable")
}

/**
 * Why an upload was not taken, in this page's own words. A code this build does not know reads as a refusal,
 * and a reason the provider gave is shown as the provider's own words beside the line rather than as the line.
 */
internal fun uploadFailureText(s: Strings, failed: SkinUploadStatus.Failed): String {
    val line = when (failed.code) {
        SkinUploadStatus.Failed.NO_SESSION -> s.text("uploadFailedNoSession")
        SkinUploadStatus.Failed.UNREADABLE -> s.text("uploadFailedUnreadable")
        SkinUploadStatus.Failed.WRONG_SIZE -> s.text("uploadFailedWrongSize")
        SkinUploadStatus.Failed.WRONG_FORMAT -> s.text("uploadFailedWrongFormat")
        SkinUploadStatus.Failed.HD_NOT_ALLOWED -> s.text("uploadFailedHd")
        else -> s.text("uploadFailedRefused")
    }
    val said = failed.detail?.takeIf { it.isNotBlank() } ?: return line
    return "$line ($said)"
}
