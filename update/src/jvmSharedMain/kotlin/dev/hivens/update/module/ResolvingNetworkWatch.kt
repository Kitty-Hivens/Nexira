package dev.hivens.update.module

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.InetAddress
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Waits for a network by asking every [every] whether [host] resolves. A name that resolves is the cheapest sign that
 * the machine reaches anything at all, and the update itself finds out whether the host answers. Nothing is sent but
 * the name lookup.
 */
class ResolvingNetworkWatch(
    private val host: String = "api.github.com",
    private val every: Duration = 15.seconds,
    private val resolves: (String) -> Boolean = { name -> runCatching { InetAddress.getByName(name) }.isSuccess },
) : NetworkWatch {
    override suspend fun awaitOnline() {
        while (!withContext(Dispatchers.IO) { resolves(host) }) delay(every)
    }
}
