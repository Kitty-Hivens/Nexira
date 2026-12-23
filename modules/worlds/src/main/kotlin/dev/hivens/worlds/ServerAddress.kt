package dev.hivens.worlds

import java.net.IDN

/** Where a server of the game's list is. [port] is null for the game's own, typed or not, and then the host's record may name another. */
internal data class ServerAddress(val host: String, val port: Int?) {
    /** Whether [host] is a name, which alone can keep a record. */
    val isNamed: Boolean get() = ':' !in host && !host.all { it.isDigit() || it == '.' }

    companion object {
        const val DEFAULT_PORT = 25565

        /** [typed] as the game reads it: a host, a host with a port, or an IPv6 address in brackets. Null where it is none of them. */
        fun of(typed: String): ServerAddress? {
            val text = typed.trim()
            val host: String
            val port: String?
            if (text.startsWith('[')) {
                val end = text.indexOf(']').takeIf { it > 1 } ?: return null
                host = text.substring(1, end)
                port = text.substring(end + 1).takeIf { it.isNotEmpty() }?.let { if (it[0] == ':') it.drop(1) else return null }
            } else if (text.count { it == ':' } == 1) {
                host = text.substringBefore(':')
                port = text.substringAfter(':')
            } else {
                host = text
                port = null
            }
            val number = port?.let { typedPort -> typedPort.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null }
            // A name in another script is asked for in the form the network knows it by.
            val known = try {
                if (':' in host) host else IDN.toASCII(host)
            } catch (_: IllegalArgumentException) {
                return null
            }
            return known.takeIf { it.isNotEmpty() }?.let { ServerAddress(it, number.takeIf { port -> port != DEFAULT_PORT }) }
        }
    }
}
