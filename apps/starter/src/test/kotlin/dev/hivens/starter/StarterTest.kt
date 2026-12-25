package dev.hivens.starter

import dev.hivens.update.sets.KEY_ALGORITHM
import dev.hivens.update.sets.Layer
import dev.hivens.update.sets.LayerFile
import dev.hivens.update.sets.ReleaseIndex
import dev.hivens.update.sets.SetStore
import dev.hivens.update.sets.SignedIndex
import dev.hivens.update.sets.TrustedKey
import dev.hivens.update.sets.encode
import kotlinx.coroutines.runBlocking
import java.nio.file.Files
import java.nio.file.Path
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import kotlin.io.path.createTempDirectory
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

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

    /**
     * The watchdog of a launcher from before the sets puts the old file back where the new one ends with the marker
     * still beside it, and a starter that handed over ends at once.
     */
    @Test
    fun `a start handed to a set ends the probation of the file that was started`() {
        if (System.getProperty("os.name").startsWith("Windows")) return
        val keys = KeyPairGenerator.getInstance(KEY_ALGORITHM).apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()
        val trusted = listOf(TrustedKey("test", Base64.getEncoder().encodeToString(keys.public.encoded)))
        val java = UP.toByteArray()
        val sha = MessageDigest.getInstance("SHA-256").digest(java).joinToString("") { "%02x".format(it) }
        val file = LayerFile(java.size.toLong(), sha, executable = true)
        val index = ReleaseIndex(version = "2.5.1", platform = "linux-x64", layers = listOf(Layer("runtime", "runtime.layer", java.size.toLong(), sha, mapOf("runtime/bin/java" to file))))
        val bytes = index.encode()
        val store = SetStore(dir.resolve(SetStore.DIR))
        val set = runBlocking { store.assemble(index, bytes, SignedIndex.sign(bytes, "test", keys.private), fetch = { _, into -> into.writeBytes(java) }) }
        store.switchTo(set.name)
        val exe = Files.writeString(dir.resolve("Nexira.AppImage"), "NEW")
        val pending = Files.writeString(dir.resolve("Nexira.AppImage.update-pending"), "")

        assertEquals(Starter.HANDED, Starter(dir, "2.5.0", trusted, "linux-x64", wrapper = exe).run(emptyArray()))

        assertFalse(Files.exists(pending))
    }

    private companion object {
        /** Stands in for a set's runtime: finds the health file in its arguments and writes it. */
        const val UP = """#!/bin/sh
for a in "${'$'}@"; do case "${'$'}a" in -Dnexira.set.health=*) f="${'$'}{a#-Dnexira.set.health=}";; esac; done
echo up > "${'$'}f"
"""
    }
}
