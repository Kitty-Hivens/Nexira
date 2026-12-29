package dev.hivens.diagnostics

import dev.hivens.diagnostics.api.DiagnosticBundle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Path
import java.nio.file.Paths
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BundlesTest {

    private val bundles = Bundles(CoroutineScope(Dispatchers.Default))

    private fun settled(): DiagnosticBundle = runBlocking { withTimeout(5_000) { bundles.state.first { !it.making } } }

    @Test
    fun `one is made at a time, and is shown once it is there`() {
        val release = CountDownLatch(1)
        val shown = CountDownLatch(1)
        val times = AtomicInteger()
        val archive: () -> Path = { times.incrementAndGet(); release.await(); Paths.get("a.zip") }
        bundles.make(archive) { shown.countDown() }
        assertTrue(bundles.state.value.making)
        bundles.make(archive) {}
        release.countDown()
        assertEquals(DiagnosticBundle(file = "a.zip"), settled())
        shown.await()
        assertEquals(1, times.get())
    }

    @Test
    fun `one that failed says why, keeps the last that worked, and can be tried again`() {
        bundles.make({ Paths.get("a.zip") }) {}
        settled()
        bundles.make({ error("disk full") }) {}
        assertEquals(DiagnosticBundle(file = "a.zip", failure = "disk full"), settled())
        bundles.make({ Paths.get("b.zip") }) {}
        assertEquals(DiagnosticBundle(file = "b.zip"), settled())
    }
}
