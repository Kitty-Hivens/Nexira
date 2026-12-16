package dev.hivens.mottie

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import dev.hivens.scope.rememberScopedSource
import dev.hivens.scope.valueOrNull
import dev.hivens.wardrobe.api.CapeStanding
import dev.hivens.wardrobe.api.LookView
import dev.hivens.wardrobe.api.PlayerRef
import dev.hivens.wardrobe.api.WardrobeKeys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Image
import java.nio.file.Path
import kotlin.io.path.readBytes

/** One skin or cape with its picture read. */
class Look(private val view: LookView, val picture: ImageBitmap) {
    val id: String get() = view.id
    val name: String get() = view.name
    val slim: Boolean get() = view.slim
    val own: Boolean get() = !view.standard
}

/** The wardrobe as the module answers it, each look with its picture. */
class Looks(
    val own: List<Look>,
    val standard: List<Look>,
    val capes: List<Look>,
    val wornSkin: Look?,
    val wornCape: Look?,
    val account: PlayerRef?,
    val capeStanding: CapeStanding,
) {
    val skins: List<Look> = own + standard

    /** What somebody with no skin is shown in, as the game does it. Null where not even a standard one could be had. */
    val fallback: Look? = standard.firstOrNull() ?: own.firstOrNull()
}

/** The wardrobe off its key, or null until it has been read. A look is there once its picture is. */
@Composable
fun rememberLooks(): Looks? {
    val view = rememberScopedSource(WardrobeKeys.Wardrobe).valueOrNull() ?: return null
    val pictures = remember { mutableStateMapOf<String, ImageBitmap>() }
    LaunchedEffect(view) {
        (view.skins + view.standard + view.capes).filter { it.id !in pictures }.forEach { look ->
            withContext(Dispatchers.IO) { decode(Path.of(look.texture)) }?.let { pictures[look.id] = it }
        }
    }
    fun looks(all: List<LookView>) = all.mapNotNull { look -> pictures[look.id]?.let { Look(look, it) } }
    val own = looks(view.skins)
    val standard = looks(view.standard)
    val capes = looks(view.capes)
    return Looks(
        own, standard, capes,
        wornSkin = (own + standard).find { it.id == view.wornSkin }, wornCape = capes.find { it.id == view.wornCape },
        account = view.account, capeStanding = view.capeStanding,
    )
}

internal fun decode(file: Path): ImageBitmap? =
    runCatching { Image.makeFromEncoded(file.readBytes()).toComposeImageBitmap() }.getOrNull()
