package dev.hivens.net.local

import java.lang.management.ManagementFactory
import java.net.InetAddress
import java.net.spi.InetAddressResolver
import java.net.spi.InetAddressResolver.LookupPolicy
import java.util.stream.Stream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NoLocalNetworkTest {

    /** A system resolver that says which names reached it and answers each with an address of its own. */
    private class Recording : InetAddressResolver {
        val asked = ArrayList<String>()

        override fun lookupByName(host: String, lookupPolicy: LookupPolicy): Stream<InetAddress> {
            asked += host
            return Stream.of(InetAddress.getByAddress(host, byteArrayOf(93, 184.toByte(), 216.toByte(), 34)))
        }

        override fun lookupByAddress(addr: ByteArray): String = "reverse"
    }

    private val both = LookupPolicy.of(LookupPolicy.IPV4 or LookupPolicy.IPV6)

    @Test
    fun `names only the local network could answer are this machine, and the system is not asked`() {
        val system = Recording()
        val resolver = NoLocalNetworkResolver(system)
        for (name in listOf("Harus-MacBook-Pro.local", "printer.LOCAL.", "fileserver")) {
            val answers = resolver.lookupByName(name, both).toList()
            assertTrue(answers.isNotEmpty() && answers.all { it.isLoopbackAddress }, "$name: $answers")
        }
        assertEquals(emptyList(), system.asked)
    }

    @Test
    fun `every other name is the system's`() {
        val system = Recording()
        val resolver = NoLocalNetworkResolver(system)
        val names = listOf("api.github.com", "localhost", "smrt.hivens.dev")
        names.forEach { resolver.lookupByName(it, both).toList() }
        assertEquals(names, system.asked)
    }

    @Test
    fun `an IPv6 only lookup gets the IPv6 loopback, and one that prefers it gets it first`() {
        val resolver = NoLocalNetworkResolver(Recording())
        val only6 = resolver.lookupByName("mac.local", LookupPolicy.of(LookupPolicy.IPV6)).toList()
        assertEquals(listOf(InetAddress.getByName("::1")), only6.map { InetAddress.getByAddress(it.address) })
        val first6 = resolver.lookupByName("mac.local", LookupPolicy.of(LookupPolicy.IPV4 or LookupPolicy.IPV6 or LookupPolicy.IPV6_FIRST)).toList()
        assertTrue(first6.first().address.size == 16)
    }

    @Test
    fun `addresses and the loopback name are not names of the local network`() {
        listOf("127.0.0.1", "::1", "fe80::1", "localhost", "").forEach { assertFalse(isLocalNetworkName(it), it) }
    }

    /**
     * The JDK takes the resolver from the class path: a `.local` name answers as this machine in this very JVM, and
     * the name of the runtime, which Xodus asks for as it locks a database, is had without asking the network.
     */
    @Test
    fun `the runtime takes it from the class path`() {
        assertTrue(InetAddress.getByName("nexira-test.local").isLoopbackAddress)
        assertTrue('@' in ManagementFactory.getRuntimeMXBean().name)
    }
}
