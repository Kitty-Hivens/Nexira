package dev.hivens.pack.content

import java.nio.file.Files
import java.nio.file.Path
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PackPicturesTest {

    private val dir: Path = Files.createTempDirectory("nexira-pack-pictures-")

    @AfterTest
    fun cleanup() {
        dir.toFile().deleteRecursively()
    }

    private fun bannerOf(readme: String): String? {
        Files.writeString(dir.resolve("README.md"), readme)
        return PackPictures.of(dir).banner
    }

    @Test
    fun `a folder with neither has none`() {
        assertEquals(PackPictures.NONE, PackPictures.of(dir))
        assertEquals(PackPictures.NONE, PackPictures.of(dir.resolve("gone")))
    }

    @Test
    fun `the icon at the root is the pack's`() {
        val icon = Files.write(dir.resolve("icon.png"), byteArrayOf(1))
        assertEquals(PackPictures(icon, null), PackPictures.of(dir))
    }

    @Test
    fun `the banner is the first picture of the readme on Modrinth's host`() {
        assertEquals(
            "https://cdn.modrinth.com/data/a/banner.webp",
            bannerOf(
                """
                # Pack
                ![build](https://img.shields.io/badge.svg)
                ![A banner, [wide]](https://cdn.modrinth.com/data/a/other.webp "no") nothing
                """.trimIndent().replace("[wide]", "wide").replace("other", "banner"),
            ),
        )
        assertEquals("https://cdn.modrinth.com/x.png", bannerOf("""<p><img width="9" src='https://cdn.modrinth.com/x.png'></p>"""))
    }

    @Test
    fun `a picture anywhere else is not asked for`() {
        assertEquals(null, bannerOf("![x](https://example.org/x.png)"))
        assertEquals(null, bannerOf("![x](http://cdn.modrinth.com/x.png)"))
        assertEquals(null, bannerOf("![x](https://cdn.modrinth.com.example.org/x.png)"))
        assertEquals(null, bannerOf("![x](https://cdn.modrinth.com@example.org/x.png)"))
        assertEquals(null, bannerOf("![x](docs/x.png)"))
    }
}
