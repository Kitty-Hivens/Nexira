package dev.hivens.console.page

import dev.hivens.console.page.generated.resources.Res
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertTrue

/** The idle console's bundled pictures ship with the module that reads them, where a miss would pass in silence. */
class ConsoleArtTest {

    @Test
    fun `the bundled art file is the module's own and holds pictures`() = runBlocking {
        assertTrue(parseArtBlocks(Res.readBytes("files/console_empty_art.txt").decodeToString()).isNotEmpty())
    }
}
