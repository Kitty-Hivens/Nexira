package dev.hivens.starter

import java.nio.file.Path
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the starter tells whoever started it where no set an update made may run. */
class StarterTest {

    private val dir: Path = createTempDirectory("starter")

    @AfterTest
    fun cleanUp() {
        val _ = dir.toFile().deleteRecursively()
    }

    @Test
    fun `a data folder with no set starts the installed launcher`() {
        assertEquals(Starter.RUN_HERE, Starter(dir, "2.5.0", wrapper = null).run(emptyArray()))
    }

    @Test
    fun `a launcher that trusts no key starts itself whatever the folder holds`() {
        assertEquals(Starter.RUN_HERE, Starter(dir, "2.5.0", trusted = emptyList(), wrapper = null).run(emptyArray()))
    }
}
