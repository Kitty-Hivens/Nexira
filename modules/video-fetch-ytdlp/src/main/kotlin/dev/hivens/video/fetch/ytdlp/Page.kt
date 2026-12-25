package dev.hivens.video.fetch.ytdlp

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlin.math.roundToInt

/** What yt-dlp read off a page: [json] as it said it, which it takes back to fetch from, and what is needed of it here. */
internal class Page(val json: String, val title: String?, val by: String?, val pictureUrl: String?, val files: List<PageFile>) {
    /** The qualities that can be fetched, the best first. [joins] is whether a picture and a sound can be made one. */
    fun qualities(joins: Boolean): List<Int> = pictures(joins).mapNotNull { it.quality }.distinct().sortedDescending()

    /**
     * What to fetch for [quality]: a file that is whole, or a picture and its sound. Where it is not there, the nearest under
     * it, else the least above. Nothing where the page tells no qualities, which leaves the choice to yt-dlp.
     */
    fun choose(quality: Int?, joins: Boolean): List<PageFile> {
        val offered = qualities(joins)
        val best = quality?.let { asked -> offered.firstOrNull { it <= asked } ?: offered.lastOrNull() } ?: return emptyList()
        val pictures = pictures(joins).filter { it.quality == best }
        // They come from the worst to the best, the smaller of two alike being the better. Pieces are only for a page with no file.
        val picture = pictures.lastOrNull { it.plain } ?: pictures.last()
        return if (picture.sound) listOf(picture) else listOfNotNull(picture, sound())
    }

    private fun pictures(joins: Boolean): List<PageFile> {
        val joinable = joins && sound() != null
        return files.filter { it.picture && it.quality != null && (it.sound || joinable) }
    }

    /** The best one in two channels: more of them make a file several times as large that is folded into two again. */
    private fun sound(): PageFile? {
        val sounds = files.filter { it.sound && !it.picture }
        return sounds.lastOrNull { it.plain && it.channels == 2 } ?: sounds.lastOrNull { it.plain } ?: sounds.lastOrNull()
    }

    companion object {
        fun of(json: String): Page {
            val said = Json.parseToJsonElement(json).jsonObject
            return Page(
                json,
                title = said.word("title"),
                by = said.word("artist") ?: said.word("channel") ?: said.word("uploader"),
                pictureUrl = said.word("thumbnail"),
                files = (said["formats"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::file) },
            )
        }

        private fun file(said: JsonObject): PageFile? {
            val id = said.word("format_id") ?: return null
            // `none` is a picture or a sound that is not there. A page that says nothing of one has it.
            val picture = said.word("vcodec") != "none"
            val sound = said.word("acodec") != "none"
            if (!picture && !sound) return null
            val width = said.number("width")
            val height = said.number("height")
            return PageFile(
                id = id,
                picture = picture,
                sound = sound,
                quality = if (picture && width != null && height != null) qualityOf(width.toInt(), height.toInt()) else null,
                channels = said.number("audio_channels")?.toInt(),
                plain = said.word("protocol") in setOf("https", "http"),
                bytes = (said.number("filesize") ?: said.number("filesize_approx"))?.toLong(),
            )
        }

        /**
         * What a video service calls a picture of this size: the lines of the 16 by 9 frame it fills, lying or standing. A film
         * of 1920 by 804 is 1080, and so is a phone's 1080 by 1920.
         */
        fun qualityOf(width: Int, height: Int): Int = maxOf(minOf(width, height), (maxOf(width, height) * 9 / 16.0).roundToInt()).let { lines ->
            // 854 by 480 is a rounded frame of 480.
            NAMED.firstOrNull { kotlin.math.abs(it - lines) <= 2 } ?: lines
        }

        private val NAMED = listOf(144, 240, 360, 480, 720, 1080, 1440, 2160, 4320)
        private fun JsonObject.word(name: String): String? = (this[name] as? JsonPrimitive)?.contentOrNull?.takeIf(String::isNotBlank)
        private fun JsonObject.number(name: String): Double? = (this[name] as? JsonPrimitive)?.doubleOrNull
    }
}

/** One file a page offers. [plain] is one that is fetched as it is, and not put together from pieces. */
internal class PageFile(val id: String, val picture: Boolean, val sound: Boolean, val quality: Int?, val channels: Int?, val plain: Boolean, val bytes: Long?)

/**
 * The pages read last, so another quality of a video asks its page nothing. The addresses in one last for some hours, and it is
 * kept for less.
 */
internal class Pages(private val clock: () -> Long = System::nanoTime) {
    private class Kept(val page: Page, val atNanos: Long)

    private val kept = object : LinkedHashMap<String, Kept>() {
        override fun removeEldestEntry(eldest: Map.Entry<String, Kept>): Boolean = size > MOST
    }

    @Synchronized
    fun of(url: String): Page? = kept[url]?.takeIf { clock() - it.atNanos < LAST_NANOS }?.page

    @Synchronized
    fun keep(url: String, page: Page) {
        kept.remove(url)
        kept[url] = Kept(page, clock())
    }

    @Synchronized
    fun forget(url: String) {
        kept.remove(url)
    }

    private companion object {
        /** One is a megabyte of what its page said. */
        const val MOST = 4
        const val LAST_NANOS = 3_600L * 1_000_000_000L
    }
}
