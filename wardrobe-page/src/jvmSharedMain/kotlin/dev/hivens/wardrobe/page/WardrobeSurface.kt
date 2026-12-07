package dev.hivens.wardrobe.page

import dev.hivens.ui.nx.NxSpinner
import dev.hivens.ui.nx.NxText
import dev.hivens.ui.theme.NxType
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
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
import dev.hivens.accounts.api.SkinUpload
import dev.hivens.accounts.api.SkinUploadStatus
import dev.hivens.i18n.api.Strings
import dev.hivens.accounts.api.outcomeOf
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
import dev.hivens.accounts.api.Permitted
import dev.hivens.wardrobe.page.skins.DefaultSkinProvider
import dev.hivens.wardrobe.page.skins.SkinLibrary
import dev.hivens.wardrobe.page.skins.skinContentHash
import dev.hivens.ui.puppet.PuppetClick
import dev.hivens.ui.puppet.PuppetScreen
import dev.hivens.ui.skin3d.Cycles
import dev.hivens.ui.skin3d.PoseSource
import dev.hivens.ui.skin3d.Poses
import dev.hivens.ui.skin3d.SkinFraming
import dev.hivens.ui.skin3d.SkinView3D
import dev.hivens.ui.skin3d.asSource
import dev.hivens.ui.skin3d.layered
import dev.hivens.ui.skin3d.rememberSkinViewState
import dev.hivens.widget.api.FileRequest
import dev.hivens.scope.LocalScope
import dev.hivens.widget.api.WindowKeys
import dev.hivens.widget.api.pickFiles
import dev.hivens.scope.rememberScopedCommand
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.rememberScopedAction
import dev.hivens.scope.valueOrNull
import dev.hivens.widget.model.Widget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.hivens.ui.nx.decodeRaster
import java.io.File
import java.nio.file.Files
import java.util.UUID
import dev.hivens.ui.theme.NxInk
import dev.hivens.ui.theme.NxColor
import dev.hivens.ui.theme.Status

private const val SC_KEY = AccountKeys.SMARTYCRAFT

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
// import a PNG, pick one to preview, apply it to SmartyCraft, or delete it.
// Mojang apply + default skins + capes build on this.
@Composable
fun WardrobeSurface(session: SessionView?, onBack: () -> Unit) {
    val s = strings(WardrobePageModule.ID)
    PuppetScreen("Wardrobe")
    // The window frame carries the visible back arrow, so the screen draws none.
    // Automation has no frame to click, and without this the wardrobe was the one
    // screen a driver could enter and not leave.
    PuppetClick("wardrobe.back") { onBack() }

    // What the wardrobe is made from, this module's own, which a page drawn where the module is not brought in lacks.
    val skins = wardrobeSkins() ?: return

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        // Title lives in the top-bar breadcrumb now -- no in-screen duplicate.
        NxSurface(SurfaceKind.Panel, modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (session == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    NxText(s.text("wardrobeSignedOut"), style = NxType.bodyMedium, color = NxInk.quiet)
                }
            } else {
                Wardrobe(session, skins)
            }
        }
    }
}

// One pass over the library index, read off the UI thread. The library
// doubles as the history -- the last-applied entry (per kind) is active.
private data class WardrobeData(
    val skins: List<SkinLibrary.Entry> = emptyList(),
    val capes: List<SkinLibrary.Entry> = emptyList(),
    val activeSkinId: String? = null,
    val activeCapeId: String? = null,
)

/**
 * Whether the cape block (import tile, cards, apply) renders at all. Only a POSITIVE finding hides
 * it: no account to apply it to, or an account whose own service says the cape is not permitted.
 * Unknown fails open with the hint, since a cape offered wrongly costs one refused upload while one
 * hidden wrongly leaves somebody entitled to it with nothing to read.
 *
 * Why it is permitted is not asked here. The service that holds the account decides that, and in
 * SmartyCraft's case it is about leading a clan, which is theirs to know and not a wardrobe's.
 */
internal fun capeSectionVisible(hasScAccount: Boolean, cape: Permitted): Boolean = when {
    !hasScAccount -> false
    cape == Permitted.No -> false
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
private fun Wardrobe(session: SessionView, skins: WardrobeSkins) {
    val s = strings(WardrobePageModule.ID)
    val library = skins.library
    val skinManager = skins.skins
    val defaultSkinProvider = skins.defaults
    val appearances = skins.appearances
    val scope = rememberCoroutineScope()
    // The apply does not stop because the reader left the screen, the same as the
    // profile's own upload, and neither does the wait for how it ended.
    val applyScope = skins.appScope
    // The upload is the accounts module's, signed with the account's own session,
    // which this never holds.
    val uploadSkin = rememberScopedCommand(AccountKeys.UploadSkin)
    val level = LocalScope.current

    var refreshKey by remember { mutableIntStateOf(0) }
    var selectedId by remember { mutableStateOf<String?>(null) }
    var selectedCapeId by remember { mutableStateOf<String?>(null) }
    var selectedDefault by remember { mutableStateOf<DefaultSkinProvider.DefaultSkin?>(null) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val pick = rememberScopedCommand(WindowKeys.PickFiles)

    val data by produceState(WardrobeData(), refreshKey) {
        value = withContext(Dispatchers.IO) {
            WardrobeData(
                skins = library.list(SkinLibrary.Kind.Skin),
                capes = library.list(SkinLibrary.Kind.Cape),
                activeSkinId = library.activeId(SkinLibrary.Kind.Skin),
                activeCapeId = library.activeId(SkinLibrary.Kind.Cape),
            )
        }
    }

    // Decoded library PNGs keyed by entry id. Content per id is immutable
    // (apply never rewrites a file, import mints a new id), so each entry
    // decodes exactly once -- a refresh re-lists the index without re-decoding
    // or re-rasterizing anything already on screen, which is what used to
    // hitch the whole grid on every apply.
    //
    // Decoding is IO and the map is snapshot state: the read happens on the pool,
    // the write on the composition's own thread. Assigning from inside the worker
    // used whatever snapshot the coroutine had inherited and threw once that one
    // had been left behind.
    val bitmaps = remember { mutableStateMapOf<String, ImageBitmap>() }
    LaunchedEffect(data) {
        for (entry in data.skins + data.capes) {
            if (bitmaps.containsKey(entry.id)) continue
            val decoded = withContext(Dispatchers.IO) { library.bytes(entry.id)?.let(::decodeSkin) } ?: continue
            bitmaps[entry.id] = decoded
        }
    }

    // Default skins are extracted from a provisioned client jar on the IO pool; the
    // grid stays empty until that resolves (or no client jar carries them yet).
    val defaults by produceState(emptyList()) {
        value = withContext(Dispatchers.IO) { defaultSkinProvider.list() }
    }
    val defaultBitmaps = remember { mutableStateMapOf<String, ImageBitmap>() }
    LaunchedEffect(defaults) {
        for (def in defaults) {
            if (defaultBitmaps.containsKey(def.name)) continue
            val decoded = withContext(Dispatchers.IO) {
                runCatching { Files.readAllBytes(def.file) }.getOrNull()?.let(::decodeSkin)
            } ?: continue
            defaultBitmaps[def.name] = decoded
        }
    }

    val selectedBitmap = selectedId?.let { bitmaps[it] }
    val defaultBitmap = selectedDefault?.let { defaultBitmaps[it.name] }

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
                scope.launch {
                    withContext(Dispatchers.IO) { library.delete(id) }
                    bitmaps.remove(id)
                    if (selectedId == id) selectedId = null
                    if (selectedCapeId == id) selectedCapeId = null
                    refreshKey++
                }
            },
            onDismiss    = { pendingDelete = null },
        )
    }
    // The stored SmartyCraft account, as the accounts module lists it.
    val scSession = rememberScopedSource(AccountKeys.Accounts).valueOrNull()?.firstOrNull { it.providerKey == SC_KEY }

    // Cape capability. Fast path: a fresh login already said "no clan", no
    // network needed. Otherwise the public player page decides -- it works
    // regardless of how stale the persisted session is (pre-field sessions
    // never resolve their clan flag).
    var capePermitted by remember { mutableStateOf(Permitted.Unknown) }
    LaunchedEffect(scSession?.name, scSession?.clan, scSession?.clanResolved) {
        capePermitted = when {
            scSession == null -> Permitted.Unknown
            // What the session already carries, which costs no call: an account known to be in no
            // clan cannot wear the clan's cape, and the session says so once it has resolved that.
            scSession.clanResolved && scSession.clan == null -> Permitted.No
            else -> appearances.of(scSession.name).capePermitted
        }
    }
    val showCapes = capeSectionVisible(scSession != null, capePermitted)

    // The current server skin is the player's real look but lives on the server, not the
    // local library -- auto-import it (deduped by pixel content) so it shows among the
    // saved skins and reads as the active one. Runs once per player: a genuine server-side
    // skin change surfaces as a new entry on the next open, an identical one dedups.
    //
    // The SmartyCraft account's look, not the face's. The skin host is SmartyCraft's and
    // is asked by nickname, so a Microsoft face whose name is also taken there imported a
    // stranger's skin into the library and marked it applied.
    LaunchedEffect(scSession?.name) {
        val scName = scSession?.name ?: return@LaunchedEffect
        val bytes = skinManager.getRawSkinBytes(scName) ?: return@LaunchedEffect
        val primed = withContext(Dispatchers.IO) {
            // No pixel hash -> no dedup, so skip rather than accumulate a copy per open.
            val sha = skinContentHash(bytes) ?: return@withContext null
            val entry = library.addUnique(bytes, scName, slim = false, now = System.currentTimeMillis(), sha = sha)
            library.markApplied(entry.id, System.currentTimeMillis())
            decodeSkin(bytes)?.let { entry.id to it }
        }
        primed?.let { (id, bitmap) -> bitmaps[id] = bitmap }
        refreshKey++
    }

    fun importInto(kind: SkinLibrary.Kind, select: (String) -> Unit) {
        val pick = pick ?: return
        scope.launch {
            val picked = pickFiles(pick, FileRequest(extensions = listOf("png"))).getOrNull()?.firstOrNull() ?: return@launch
            val bytes = withContext(Dispatchers.IO) { runCatching { picked.openStream().use { it.readBytes() } }.getOrNull() } ?: return@launch
            val entry = withContext(Dispatchers.IO) {
                library.add(
                    bytes, File(picked.name).nameWithoutExtension, slim = false,
                    now = System.currentTimeMillis(), kind = kind, sha = skinContentHash(bytes),
                )
            }
            // Prime the decode cache from the bytes in hand so the preview
            // flips to the import without a placeholder frame.
            withContext(Dispatchers.IO) { decodeSkin(bytes) }?.let { bitmaps[entry.id] = it }
            select(entry.id)
            refreshKey++
        }
    }

    // Applies a skin or cape file to the signed-in SmartyCraft account -- a cape goes
    // through uploadCloak (isCloak), which the server gates to clan leaders. [markId]
    // stamps the library history when the file is a library entry (null for defaults).
    fun applyToSc(file: File, isCloak: Boolean, markId: String?) {
        val sc = scSession ?: return
        val upload = uploadSkin ?: return
        val uploads = level?.find(AccountKeys.SkinUploads)?.state ?: return
        busy = true
        error = null
        val ticket = UUID.randomUUID().toString()
        upload(SkinUpload(SC_KEY, file.path, cape = isCloak, ticket = ticket))
        // Left mid-request on the composition, the wait was cancelled whether or not
        // the server had taken it: an apply that landed was never marked or shown, and
        // the next visit's import marked the old skin applied again.
        applyScope.launch(Dispatchers.Main) {
            val outcome = uploads.outcomeOf(SC_KEY, ticket)
            busy = false
            if (outcome == SkinUploadStatus.Done) {
                withContext(Dispatchers.IO) { markId?.let { library.markApplied(it, System.currentTimeMillis()) } }
                skinManager.invalidate(sc.name)
                refreshKey++
            } else {
                error = s.text("profileUploadError", (outcome as? SkinUploadStatus.Failed)?.let { uploadFailureText(s, it) } ?: s.text("uploadFailedRefused"))
            }
        }
    }

    // The preview wears the picked cape (else the active one), so a cape can
    // be inspected on the model before applying. Follows the capability gate:
    // no cape UI, no cape on the model.
    val previewCape = if (showCapes) (selectedCapeId ?: data.activeCapeId)?.let { bitmaps[it] } else null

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
                val bmp = selectedBitmap ?: defaultBitmap
                if (bmp != null) {
                    SkinView3D(bmp, Modifier.fillMaxSize(), interactive = true, autoSpin = false, cape = previewCape, state = previewState)
                } else {
                    // The look an apply here would change, which is the SmartyCraft account's.
                    SkinHero(skinManager, scSession?.name ?: session.name, refreshKey, Modifier.fillMaxSize(), interactive = true, autoSpin = false, cape = previewCape, state = previewState)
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
                    PuppetClick("wardrobe.pose.${p.name}") {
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
            // A default skin carries no markId (it is not a library entry,
            // so it never enters the applied-history).
            val skinSel: Pair<File, String?>? = selectedId?.let { library.file(it).toFile() to it }
                ?: selectedDefault?.let { it.file.toFile() to null }
            Box(Modifier.fillMaxWidth().height(48.dp), contentAlignment = Alignment.CenterStart) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    if (scSession != null) {
                        skinSel?.let { (file, markId) ->
                            NxButton(
                                label = s.text("wardrobeApplySmartycraft"),
                                onClick = { if (!busy) applyToSc(file, isCloak = false, markId = markId) },
                                style = NxButtonStyle.Primary,
                                enabled = !busy,
                            )
                            PuppetClick("wardrobe.applySmartycraft") { if (!busy) applyToSc(file, isCloak = false, markId = markId) }
                        }
                        if (showCapes) {
                            selectedCapeId?.let { id ->
                                val capeFile = library.file(id).toFile()
                                NxButton(
                                    label = s.text("wardrobeApplyCape"),
                                    onClick = { if (!busy) applyToSc(capeFile, isCloak = true, markId = id) },
                                    style = NxButtonStyle.Secondary,
                                    enabled = !busy,
                                )
                                PuppetClick("wardrobe.applyCapeSmartycraft") { if (!busy) applyToSc(capeFile, isCloak = true, markId = id) }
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
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "skins-h", span = { GridItemSpan(maxLineSpan) }) {
                    NxSectionHeader(s.text("wardrobeSaved"), muted = true, modifier = Modifier.padding(top = 4.dp))
                }
                item(key = "add-skin") { AddTile(onClick = { importInto(SkinLibrary.Kind.Skin) { selectedId = it } }) }
                items(data.skins, key = { it.id }) { entry ->
                    SkinCard(
                        bitmap = bitmaps[entry.id],
                        name = entry.name,
                        selected = entry.id == selectedId,
                        isActive = entry.id == data.activeSkinId,
                        onClick = { selectedId = entry.id; selectedDefault = null },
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
                    item(key = "capes-hint", span = { GridItemSpan(maxLineSpan) }) {
                        NxText(
                            s.text("wardrobeCapeClanHint"),
                            style = NxType.bodySmall,
                            color = NxInk.quiet,
                        )
                    }
                    item(key = "add-cape") { AddTile(onClick = { importInto(SkinLibrary.Kind.Cape) { selectedCapeId = it } }) }
                    items(data.capes, key = { it.id }) { entry ->
                        CapeCard(
                            bitmap = bitmaps[entry.id],
                            name = entry.name,
                            selected = entry.id == selectedCapeId,
                            isActive = entry.id == data.activeCapeId,
                            onClick = { selectedCapeId = entry.id },
                            onDelete = { pendingDelete = entry.id },
                        )
                    }
                }

                // Mojang's default skins, read from a provisioned client jar (never
                // bundled). Read-only -- pick to preview / apply, no delete.
                if (defaults.isNotEmpty()) {
                    item(key = "defaults-h", span = { GridItemSpan(maxLineSpan) }) {
                        NxSectionHeader(s.text("wardrobeDefaults"), muted = true, modifier = Modifier.padding(top = 4.dp))
                    }
                    items(defaults, key = { it.name }) { def ->
                        SkinCard(
                            bitmap = defaultBitmaps[def.name],
                            name = def.name,
                            selected = def == selectedDefault,
                            isActive = false,
                            onClick = { selectedDefault = def; selectedId = null },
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
                    SkinView3D(bitmap, Modifier.fillMaxSize(), interactive = false, autoSpin = false, framing = SkinFraming.Bust)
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
    PuppetClick("wardrobe.upload") { onClick() }
}

@Composable
private fun CapeCard(
    bitmap: ImageBitmap?,
    name: String,
    selected: Boolean,
    isActive: Boolean,
    onClick: () -> Unit,
    onDelete: () -> Unit,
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
                IconButton(onClick = onDelete, modifier = Modifier.size(24.dp).layerTrigger()) {
                    Symbol(NxIcon.Delete, s.text("accountRemove"), tint = NxInk.quiet, size = 16.dp)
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

private fun decodeSkin(bytes: ByteArray): ImageBitmap? =
    runCatching { decodeRaster(bytes)?.use { it.toImageBitmap() } }.getOrNull()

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
