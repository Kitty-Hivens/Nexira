package dev.hivens.files

import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SetAsideTest {

    @Test
    fun `an unreadable file is kept whole beside its place, and one that is not there is a failure`() {
        val dir = Files.createTempDirectory("nexira-aside")
        try {
            val file = dir.resolve("notes.json").also { Files.writeString(it, "{,") }
            val kept = setAside(file).getOrThrow()
            assertFalse(Files.exists(file))
            assertTrue(kept.fileName.toString().startsWith("notes.json.unreadable-"))
            assertEquals("{,", Files.readString(kept))
            assertTrue(setAside(file).isFailure)
        } finally {
            dir.toFile().deleteRecursively()
        }
    }
}
