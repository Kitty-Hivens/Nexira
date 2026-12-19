package dev.hivens.net.local

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.UnknownHostException
import java.net.spi.InetAddressResolver
import java.net.spi.InetAddressResolver.LookupPolicy
import java.net.spi.InetAddressResolverProvider
import java.util.stream.Stream

/**
 * The resolver the JDK takes from the class path in place of its own: names on the local network are this machine,
 * every other name is the system's to answer.
 */
class NoLocalNetworkProvider : InetAddressResolverProvider() {
    override fun get(configuration: Configuration): InetAddressResolver = NoLocalNetworkResolver(configuration.builtinResolver())

    override fun name(): String = "nexira-no-local-network"
}

/** Answers [isLocalNetworkName] names with the loopback address, and asks [system] the rest. */
internal class NoLocalNetworkResolver(private val system: InetAddressResolver) : InetAddressResolver {

    override fun lookupByName(host: String, lookupPolicy: LookupPolicy): Stream<InetAddress> =
        if (isLocalNetworkName(host)) loopback(host, lookupPolicy) else system.lookupByName(host, lookupPolicy)

    override fun lookupByAddress(addr: ByteArray): String = system.lookupByAddress(addr)

    /** This machine under [host], in the families [policy] allows, the first it prefers first. */
    private fun loopback(host: String, policy: LookupPolicy): Stream<InetAddress> {
        val wants = policy.characteristics()
        val v4 = wants and LookupPolicy.IPV4 != 0
        val v6 = wants and LookupPolicy.IPV6 != 0
        val four = if (v4) Inet4Address.getByAddress(host, IPV4_LOOPBACK) else null
        val six = if (v6) Inet6Address.getByAddress(host, IPV6_LOOPBACK) else null
        val ordered = if (wants and LookupPolicy.IPV6_FIRST != 0) listOfNotNull(six, four) else listOfNotNull(four, six)
        if (ordered.isEmpty()) throw UnknownHostException(host)
        return ordered.stream()
    }

    private companion object {
        val IPV4_LOOPBACK = byteArrayOf(127, 0, 0, 1)
        val IPV6_LOOPBACK = ByteArray(16).also { it[15] = 1 }
    }
}

/**
 * Whether [host] is a name only the local network could answer: one under `.local`, which is multicast DNS by
 * definition, or a single label, which the launcher never names anywhere and which a system answers from the local
 * network as well. `localhost` and an address written out are left to the system, which answers them without asking
 * anyone.
 */
internal fun isLocalNetworkName(host: String): Boolean {
    val name = host.trimEnd('.').lowercase()
    if (name.isEmpty() || name == "localhost") return false
    if (name.endsWith(".local")) return true
    // An IPv6 literal carries colons, and an IPv4 one is no single label.
    return '.' !in name && ':' !in name
}
