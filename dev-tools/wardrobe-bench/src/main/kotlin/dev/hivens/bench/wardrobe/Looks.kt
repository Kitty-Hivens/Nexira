package dev.hivens.bench.wardrobe

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import dev.hivens.ui.skin3d.SkinModel
import dev.hivens.ui.skin3d.guessModel
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import org.jetbrains.skia.Image
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.nameWithoutExtension
import kotlin.io.path.readBytes
import kotlin.io.path.readText

/** One skin of the wardrobe. */
class Look(val id: String, val name: String, val skin: ImageBitmap, val own: Boolean, val appliedAt: Long) {
    val slim: Boolean = skin.toPixelMap().let { p -> guessModel(p.width, p.height) { x, y -> (p[x, y].alpha * 255f).toInt() } } == SkinModel.Slim
}

/** The person's own skins and the standard ones the launcher has taken out of the game, the last worn first. */
fun readLooks(data: Path): List<Look> {
    val dir = data.resolve("skins")
    val index = dir.resolve("library.json")
    val own = if (!index.exists()) emptyList() else Json.parseToJsonElement(index.readText()).jsonObject["skins"]?.jsonArray.orEmpty().mapNotNull { entry ->
        val o = entry.jsonObject
        fun text(key: String) = o[key]?.jsonPrimitive?.content
        if (text("kind") == "Cape") return@mapNotNull null
        val id = text("id") ?: return@mapNotNull null
        Look(id, text("name") ?: id, decode(dir.resolve("$id.png")) ?: return@mapNotNull null, true, o["lastAppliedAt"]?.jsonPrimitive?.longOrNull ?: 0L)
    }
    val standard = data.resolve("skin-cache/defaults").takeIf { it.exists() }?.listDirectoryEntries("*.png").orEmpty()
        .sortedBy { it.nameWithoutExtension }
        .mapNotNull { file -> decode(file)?.let { Look("default:${file.nameWithoutExtension}", file.nameWithoutExtension.replaceFirstChar(Char::uppercase), it, false, 0L) } }
    return own.sortedByDescending { it.appliedAt } + standard
}

private fun decode(file: Path): ImageBitmap? =
    runCatching { Image.makeFromEncoded(file.readBytes()).toComposeImageBitmap() }.getOrNull()
