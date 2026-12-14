package dev.hivens.scope

import androidx.compose.runtime.snapshots.Snapshot
import dev.hivens.services.ScopeLevel
import kotlinx.coroutines.Dispatchers
import kotlin.concurrent.thread
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Reading a level from inside a snapshot that was taken before somebody else touched that level.
 *
 * This is the shape of a composition: it runs inside a snapshot of its own, taken when the frame began, while
 * the application goes on building things on other threads. A read that MADE snapshot state put the new object
 * in the maker's snapshot, which the composition's older one cannot see at all, and Compose answers that with
 * "Reading a state that was created after the snapshot was taken". The Android shell met it on its first frame,
 * where the look is built on a thread of its own while the Activity composes at once.
 */
class LevelScopeSnapshotTest {

    private val key = SourceKey<String>("snapshot.race", ScopeLevel.Window)

    private fun window(): Pair<LevelScope, LevelScope> {
        val app = LevelScope.app(SourceRegistry(), MemoryLevelServices.app(), Dispatchers.Unconfined)
        return app to app.child(ScopeLevel.Window)
    }

    @Test
    fun `a key first touched by another thread is readable inside a snapshot taken before it`() {
        val (app, window) = window()
        try {
            val snapshot = Snapshot.takeMutableSnapshot()
            try {
                // Whoever reads first used to make the key's state here, on this thread and in the global
                // snapshot, which is newer than the one entered below.
                thread { window.provide(key, "from another thread") }.join()
                snapshot.enter { assertEquals("from another thread", window.find(key)?.state?.value) }
            } finally {
                snapshot.dispose()
            }
        } finally {
            app.close()
        }
    }

    @Test
    fun `a read inside a snapshot makes nothing another reader cannot see`() {
        val (app, window) = window()
        try {
            val snapshot = Snapshot.takeMutableSnapshot()
            try {
                snapshot.enter { assertNull(window.find(key)) }
            } finally {
                snapshot.dispose()
            }
            // The read above must leave nothing behind for this one to trip over, whichever snapshot it is in.
            thread { assertNull(window.find(key)) }.join()
            window.provide(key, "later")
            assertEquals("later", window.find(key)?.state?.value)
        } finally {
            app.close()
        }
    }

    @Test
    fun `a reader that found nothing is woken when the key arrives`() {
        val (app, window) = window()
        try {
            var reads = 0
            val observer = Snapshot.registerApplyObserver { _, _ -> reads += 1 }
            try {
                assertNull(window.find(key))
                window.provide(key, "arrived")
                Snapshot.sendApplyNotifications()
                assertTrue(reads > 0, "providing the key told nobody, so a reader that found none never looks again")
            } finally {
                observer.dispose()
            }
        } finally {
            app.close()
        }
    }
}
