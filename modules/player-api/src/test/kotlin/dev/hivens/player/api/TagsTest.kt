package dev.hivens.player.api

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * What a track says of itself once its file's tags are read.
 */
class TagsTest {

    private val file: Path = Path.of("/music/09 - a long file name.flac")

    private fun read(tags: Map<String, String>, file: Path) = fileTrack("1", file).tagged(tags, cover = null)

    @Test
    fun `lowercase id3 keys land on their fields`() {
        val info = read(mapOf("title" to "Bus Stop", "artist" to "Jun Maeda", "album" to "Hikarizaka"), file)
        assertEquals("Bus Stop", info.title)
        assertEquals("Jun Maeda", info.artist)
        assertEquals("Hikarizaka", info.album)
    }

    @Test
    fun `uppercase vorbis keys land on the same fields`() {
        val info = read(mapOf("TITLE" to "Bus Stop", "ARTIST" to "Jun Maeda"), file)
        assertEquals("Bus Stop", info.title)
        assertEquals("Jun Maeda", info.artist)
    }

    @Test
    fun `an album artist stands in for a missing artist`() {
        assertEquals("Anri Kumaki", read(mapOf("album_artist" to "Anri Kumaki"), file).artist)
        assertEquals("Anri Kumaki", read(mapOf("ALBUMARTIST" to "Anri Kumaki"), file).artist)
        assertEquals("Anri Kumaki", read(mapOf("performer" to "Anri Kumaki"), file).artist)
    }

    @Test
    fun `the first alias present wins over later ones`() {
        val info = read(mapOf("artist" to "Soloist", "album_artist" to "Compilation"), file)
        assertEquals("Soloist", info.artist)
    }

    @Test
    fun `a blank tag counts as absent`() {
        // Players write empty frames, and an empty artist line is worse than none.
        val info = read(mapOf("title" to "   ", "artist" to "", "album" to "\t"), file)
        assertEquals("09 - a long file name", info.title, "a blank title falls through to the file name")
        assertNull(info.artist)
        assertNull(info.album)
    }

    @Test
    fun `surrounding whitespace is trimmed`() {
        val info = read(mapOf("title" to "  Bus Stop\n", "artist" to " Jun Maeda "), file)
        assertEquals("Bus Stop", info.title)
        assertEquals("Jun Maeda", info.artist)
    }

    @Test
    fun `an untagged file is titled by its name without the extension`() {
        val info = read(emptyMap(), file)
        assertEquals("09 - a long file name", info.title)
        assertNull(info.artist)
        assertNull(info.album)
        assertNull(info.picture)
    }

    @Test
    fun `a name with no extension is taken whole`() {
        assertEquals("README", read(emptyMap(), Path.of("/music/README")).title)
    }

    // ---- mojibake repair -------------------------------------------------

    @Test
    fun `a gbk tag mislabelled as latin-1 is repaired`() {
        // The osu case, from a real file: a Japanese title written in GBK by a
        // Chinese-locale tagger, its frame declared ISO-8859-1, so the decoder
        // handed back Latin-1 noise. The '?' is a byte the file itself already
        // lost, and it stays lost.
        val bytes = byteArrayOf(
            0x8f.toByte(), 0x72.toByte(), 0xa3.toByte(), 0xac.toByte(), 0xcf.toByte(), 0xfc.toByte(),
            0x3f.toByte(), 0xbb.toByte(), 0xa8.toByte(), 0xbb.toByte(), 0xf0.toByte(),
        )
        assertEquals("弐，宵?花火", repairMojibake(String(bytes, Charsets.ISO_8859_1)))
    }

    @Test
    fun `a utf-8 tag mislabelled as latin-1 is repaired`() {
        val garbage = String("音楽".toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1)
        assertEquals("音楽", repairMojibake(garbage))
    }

    @Test
    fun `plain ascii is left untouched`() {
        assertEquals("audio", repairMojibake("audio"))
        assertEquals("Bus Stop", repairMojibake("Bus Stop"))
    }

    @Test
    fun `legitimate accented latin-1 is not mistaken for mojibake`() {
        // Mostly ASCII with the odd accent, so the high-byte ratio never trips the
        // repair and the umlaut and accent stay themselves.
        assertEquals("Motörhead", repairMojibake("Motörhead"))
        assertEquals("Café del Mar", repairMojibake("Café del Mar"))
        assertEquals("Über", repairMojibake("Über"))
    }

    @Test
    fun `text already in unicode is returned as is`() {
        // Above U+00FF, so it cannot be a Latin-1 mis-decode: a tag read correctly
        // the first time is not touched.
        assertEquals("宵闇花火", repairMojibake("宵闇花火"))
    }

    @Test
    fun `a mislabelled tag reaches the title field`() {
        val garbage = String("夜想曲".toByteArray(Charsets.UTF_8), Charsets.ISO_8859_1)
        assertEquals("夜想曲", read(mapOf("title" to garbage), file).title)
    }
}
