package dev.hivens.server.address

import org.slf4j.LoggerFactory
import java.util.Hashtable
import javax.naming.NamingException
import javax.naming.directory.InitialDirContext

/** The record a domain may keep of where its game server really is, `_minecraft._tcp`, which the game follows as well. */
object ServerRecord {
    private val log = LoggerFactory.getLogger(ServerRecord::class.java)

    /** Whether the system has a way to ask. A phone has none. */
    val canBeAsked: Boolean by lazy {
        try {
            Class.forName("javax.naming.directory.InitialDirContext") != null
        } catch (_: ClassNotFoundException) {
            false
        } catch (_: LinkageError) {
            false
        }
    }

    /**
     * Where the server of [address] really stands: where the record of its domain says for a name with no port of its own,
     * and at the address itself for any other. [ask] looks a record up, over the network.
     */
    fun follow(address: ServerAddress, ask: (String) -> ServerAddress? = ::of): ServerAddress =
        if (address.port == null && address.isNamed) ask(address.host) ?: address else address

    /** Where [host] says its server is, or null where it says nothing or the system has no way to ask. */
    fun of(host: String): ServerAddress? = try {
        val directory = InitialDirContext(
            Hashtable(
                mapOf(
                    "java.naming.factory.initial" to "com.sun.jndi.dns.DnsContextFactory",
                    "java.naming.provider.url" to "dns:",
                    "com.sun.jndi.dns.timeout.initial" to "1500",
                    "com.sun.jndi.dns.timeout.retries" to "1",
                ),
            ),
        )
        try {
            directory.getAttributes("_minecraft._tcp.$host", arrayOf("SRV")).get("srv")?.get()?.toString()?.let(::parse)
        } finally {
            directory.close()
        }
    } catch (e: NamingException) {
        log.debug("{} keeps no record of its server ({})", host, e.message)
        null
    } catch (e: LinkageError) {
        // A phone has no naming in its runtime.
        log.debug("The records of {} cannot be asked for here", host, e)
        null
    }

    /** A record as it is written: priority, weight, port and the host with a dot at its end. */
    internal fun parse(record: String): ServerAddress? {
        val parts = record.trim().split(Regex("\\s+"))
        val port = parts.getOrNull(2)?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
        val host = parts.getOrNull(3)?.trimEnd('.')?.takeIf { it.isNotEmpty() } ?: return null
        return ServerAddress(host, port)
    }
}
