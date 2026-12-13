package dev.hivens.ui.bootstrap

import dev.hivens.config.Storage
import dev.hivens.ui.host.frameOf
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.widget.model.DocumentCodec
import dev.hivens.widget.model.Frame
import dev.hivens.widget.model.StandardDocument
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.writeText
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * A window made before the store exists is made from the document the store would draw: the person's own where they
 * have one, so the frame it asks for is theirs and not the standard one's.
 */
class DocumentOnDiskTest {

    private val dir: Path = Files.createTempDirectory("document-on-disk")

    @AfterTest
    fun tearDown() {
        dir.toFile().deleteRecursively()
    }

    private val standard = StandardDocument.load()
    private val launcher = standard.start

    @Test
    fun `with no document of the person's a window has the standard frame, and nothing is written`() {
        assertEquals(frameOf(standard, launcher), frameOf(documentOnDisk(dir), launcher))
        assertFalse(dir.resolve(Storage.INTERFACE_FILE).exists())
    }

    @Test
    fun `a window is made with the frame of the person's own document over the standard one, as the store draws it`() {
        assertEquals(Frame.NONE, frameOf(standard, launcher).chrome, "the premise: the standard launcher window draws its own")
        val record = standard.compositions.getValue(launcher)
        val own = standard.copy(compositions = standard.compositions + (launcher to record.copy(frame = record.frame.copy(chrome = Frame.SYSTEM))))
        dir.resolve(Storage.INTERFACE_FILE).writeText(DocumentCodec.write(own))

        assertEquals(Frame.SYSTEM, frameOf(documentOnDisk(dir), launcher).chrome)
        val store = DocumentStore(dir.resolve(Storage.INTERFACE_FILE), { standard })
        assertEquals(frameOf(store.document.value, launcher), frameOf(documentOnDisk(dir), launcher), "before the store and after it, one frame")
    }

    @Test
    fun `a document this build cannot read leaves the window the standard frame`() {
        dir.resolve(Storage.INTERFACE_FILE).writeText("{ damaged")
        assertEquals(frameOf(standard, launcher), frameOf(documentOnDisk(dir), launcher))
    }
}
