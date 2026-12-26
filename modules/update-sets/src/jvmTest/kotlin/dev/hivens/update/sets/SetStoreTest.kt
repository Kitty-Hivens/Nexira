package dev.hivens.update.sets

import kotlinx.coroutines.runBlocking
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.security.MessageDigest
import java.util.zip.GZIPOutputStream
import kotlin.io.path.createTempDirectory
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Sets made whole beside the running one from layers, the unchanged ones taken from it, switched to and fallen back from. */
class SetStoreTest {

    private val dir: Path = createTempDirectory("set-store")
    private val store = SetStore(dir.resolve("app"))

    @AfterTest
    fun cleanUp() {
        val _ = dir.toFile().deleteRecursively()
    }

    private fun sha(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes).toHex()

    /** A layer [id] of [files], its archive as [LayerBlob] lays it out, and the archive's bytes. */
    private fun layer(id: String, files: Map<String, String>, executable: Set<String> = emptySet()): Pair<Layer, ByteArray> {
        val entries = files.mapValues { (path, text) -> LayerFile(text.length.toLong(), sha(text.toByteArray()), path in executable) }
        val blob = files.keys.sorted().joinToString("") { files.getValue(it) }.toByteArray()
        return Layer(id, "$id.layer", blob.size.toLong(), sha(blob), entries) to blob
    }

    private class Release(val index: ReleaseIndex, val blobs: Map<String, ByteArray>) {
        val bytes: ByteArray = ReleaseIndex.json.encodeToString(ReleaseIndex.serializer(), index).encodeToByteArray()
    }

    private fun release(version: String, vararg layers: Pair<Layer, ByteArray>) =
        Release(ReleaseIndex(version = version, platform = "linux-x64", layers = layers.map { it.first }), layers.associate { it.first.id to it.second })

    private val fetched = ArrayList<String>()

    private fun assemble(release: Release, fail: String? = null): InstalledSet = runBlocking {
        store.assemble(release.index, release.bytes, "sig".toByteArray(), fetch = { layer, into ->
            fetched += layer.id
            if (layer.id == fail) throw IOException("the network went away")
            into.writeBytes(release.blobs.getValue(layer.id))
        })
    }

    private val runtime = layer("runtime", mapOf("bin/java" to "jvm", "lib/modules" to "modules"), executable = setOf("bin/java"))
    private val app1 = layer("app", mapOf("lib/nexira.jar" to "app one"))
    private val app2 = layer("app", mapOf("lib/nexira.jar" to "app two", "lib/extra.jar" to "extra"))

    @Test
    fun `a set is made whole from its layers, every file where the index puts it`() {
        val set = assemble(release("2.5.0", runtime, app1))
        assertEquals("jvm", set.files.resolve("bin/java").readText())
        assertEquals("app one", set.files.resolve("lib/nexira.jar").readText())
        assertTrue(Files.isExecutable(set.files.resolve("bin/java")))
        assertNull(store.current(), "made, not switched to")
    }

    @Test
    fun `the next release takes the layers it shares with the running set from it and fetches only what changed`() {
        store.switchTo(assemble(release("2.5.0", runtime, app1)).name)
        fetched.clear()

        val next = assemble(release("2.5.1", runtime, app2))

        assertEquals(listOf("app"), fetched, "the runtime is the same archive and is not fetched")
        assertEquals("jvm", next.files.resolve("bin/java").readText())
        assertEquals("app two", next.files.resolve("lib/nexira.jar").readText())
        assertEquals("app one", store.current()!!.files.resolve("lib/nexira.jar").readText(), "the running set is untouched")
    }

    @Test
    fun `a file that does not match its digest refuses the set and leaves the running one`() {
        store.switchTo(assemble(release("2.5.0", runtime, app1)).name)
        val (good, _) = app2
        val lying = Release(ReleaseIndex(version = "2.5.1", platform = "linux-x64", layers = listOf(runtime.first, good)), mapOf("app" to "app twX".toByteArray() + "extra".toByteArray()))

        assertFailsWith<IOException> { assemble(lying) }
        assertEquals("2.5.0", store.current()!!.index.version)
    }

    @Test
    fun `an update cut off half way takes up from the layers it had finished`() {
        val next = release("2.5.0", runtime, app1)
        assertFailsWith<IOException> { assemble(next, fail = "app") }
        assertNull(store.current())
        fetched.clear()

        assemble(next)

        assertEquals(listOf("app"), fetched, "the runtime it finished before the cut is not fetched again")
    }

    @Test
    fun `switching keeps the set before to fall back to, and a rollback returns to it`() {
        val first = assemble(release("2.5.0", runtime, app1))
        store.switchTo(first.name)
        val second = assemble(release("2.5.1", runtime, app2))
        store.switchTo(second.name)

        assertEquals(second.name, store.current()?.name)
        assertEquals(first.name, store.previous()?.name)
        assertTrue(store.rollback())
        assertEquals(first.name, store.current()?.name)
        assertFalse(store.rollback(), "nothing older is kept to fall back to again")
    }

    @Test
    fun `pruning keeps the running and the previous sets and drops the rest`() {
        val sets = listOf("2.5.0", "2.5.1", "2.5.2").map { v -> assemble(release(v, runtime, layer("app", mapOf("lib/nexira.jar" to v)))).also { store.switchTo(it.name) } }
        store.prune()
        assertNull(store.set(sets[0].name))
        assertNotNull(store.set(sets[1].name))
        assertNotNull(store.set(sets[2].name))
    }

    /** The second update since a launcher was opened took the files it was running from. */
    @Test
    fun `pruning leaves the set a launcher still runs from, though two were made since`() {
        val sets = listOf("2.5.0", "2.5.1", "2.5.2").map { v -> assemble(release(v, runtime, layer("app", mapOf("lib/nexira.jar" to v)))).also { store.switchTo(it.name) } }
        store.prune(running = "2.5.0")
        sets.forEach { assertNotNull(store.set(it.name), it.name) }
        store.prune(running = "2.5.2")
        assertNull(store.set(sets[0].name), "and once it runs no more it goes")
    }

    @Test
    fun `the files a set holds of another release's layer are found by content, wherever they are in it`() {
        val before = layer("app", mapOf("lib/a.jar" to "same", "lib/b.jar" to "old", "lib/z.jar" to "moved"))
        val (next, blob) = layer("app", mapOf("lib/a.jar" to "same", "lib/b.jar" to "newer", "lib/c.jar" to "moved", "lib/vm" to "jvm"))
        val set = assemble(release("2.5.0", runtime, before))

        val held = LayerBlob.held(next, set)

        assertEquals(listOf("same", "moved", "jvm"), held.map { it.file.readText() })
        held.forEach { assertEquals(it.file.readText(), blob.decodeToString(it.offset.toInt(), (it.offset + it.size).toInt())) }
    }

    @Test
    fun `a file missing from the set or a packed layer is not held`() {
        val (layer, _) = runtime
        val set = assemble(release("2.5.0", runtime, app1))
        assertEquals(2, LayerBlob.held(layer, set).size)
        assertTrue(LayerBlob.held(layer.copy(packed = Packed(Packed.GZIP, 1, layer.sha256)), set).isEmpty())
        Files.delete(set.files.resolve("lib/modules"))
        assertEquals(1, LayerBlob.held(layer, set).size)
    }

    @Test
    fun `a layer published packed is unpacked, and a later release that publishes it unpacked still keeps it`() {
        val (layer, blob) = runtime
        val gz = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(blob) } }.toByteArray()
        val packed = layer.copy(asset = "runtime.layer.gz", packed = Packed(Packed.GZIP, gz.size.toLong(), sha(gz)))
        val set = assemble(release("2.5.0", packed to gz, app1))
        assertEquals("modules", set.files.resolve("lib/modules").readText())
        store.switchTo(set.name)
        fetched.clear()

        assemble(release("2.5.1", runtime, app2))

        assertEquals(listOf("app"), fetched, "the layer is its archive, however it was published")
    }

    @Test
    fun `a packed asset that does not match its digest is refused before it is unpacked`() {
        val (layer, blob) = runtime
        val gz = ByteArrayOutputStream().also { out -> GZIPOutputStream(out).use { it.write(blob) } }.toByteArray()
        val packed = layer.copy(asset = "runtime.layer.gz", packed = Packed(Packed.GZIP, gz.size.toLong(), sha(blob)))
        assertFailsWith<IOException> { assemble(release("2.5.0", packed to gz, app1)) }
    }

    @Test
    fun `an archive shorter or longer than its files is refused`() {
        val (layer, blob) = app1
        val into = dir.resolve("unpack")
        assertFailsWith<IOException> { LayerBlob.unpack(layer, blob.copyOf(blob.size - 1).inputStream(), into) }
        assertFailsWith<IOException> { LayerBlob.unpack(layer, (blob + 1).inputStream(), into) }
        assertTrue(!into.resolve("lib/other").exists())
    }
}
