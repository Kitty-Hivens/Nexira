package dev.hivens.launch

import dev.hivens.files.AtomicFiles
import dev.hivens.launch.runtime.loader.ResolvedLibrary
import dev.hivens.transfer.DigestAlgorithm
import dev.hivens.transfer.of
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile

/**
 * Holds the game's log4j to a configuration in which nothing said in a message is looked up.
 *
 * Minecraft 1.7 to 1.18.1 comes with a log4j that runs the lookups it finds in a line it writes, and a line of chat is one
 * (CVE-2021-44228). Mojang's cure is a configuration their own launcher starts these versions with. This is the same cure
 * with the plain lines the console reads, where Mojang's writes XML there.
 *
 * Only for the versions that have the fault: a loader that brings a log4j without it keeps the configuration it ships.
 */
class GameLogConfig(private val dataDir: Path) {

    /** The arguments for a game with [libraries] on its class path, none where its log4j is not one of those. Throws where the file cannot be written. */
    fun argsFor(libraries: List<ResolvedLibrary>): List<String> {
        val version = libraries.firstOrNull { it.coord.groupArtifact == LOG4J }?.coord?.version ?: return emptyList()
        val (major, minor) = partsOf(version)
        if (major != 2 || minor >= CURED_IN) return emptyList()
        val text = config(leavesMessages = minor >= NO_LOOKUPS_IN, debugLog = libraries.any { bringsConfig(it.path) })
        return buildList {
            add("-D$PROPERTY=${written(text).toAbsolutePath()}")
            if (minor >= SWITCH_IN) add("-Dlog4j2.formatMsgNoLookups=true")
        }
    }

    /** `2.8.1` and `2.0-beta9` alike. One that is no number counts as the oldest. */
    private fun partsOf(version: String): Pair<Int, Int> {
        val numbers = version.split('.', '-').map { it.toIntOrNull() }
        return (numbers.getOrNull(0) ?: 2) to (numbers.getOrNull(1) ?: 0)
    }

    /** Whether the jar ships a configuration of its own, which this one takes the place of. Forge's does, with a debug log in it. */
    private fun bringsConfig(jar: Path): Boolean =
        runCatching { ZipFile(jar.toFile()).use { it.getEntry("log4j2.xml") != null } }.getOrDefault(false)

    private fun written(text: String): Path {
        val bytes = text.toByteArray()
        val digest = DigestAlgorithm.SHA256.of(bytes)
        val file = dataDir.resolve(AgentExtractor.DIRECTORY).resolve("game-log-${digest.take(12)}.xml")
        // By its content, as the agents: whoever can write there could put the lookups back.
        if (!Files.exists(file) || runCatching { DigestAlgorithm.SHA256.of(file) }.getOrNull() != digest) AtomicFiles.writeBytes(file, bytes)
        return file
    }

    internal companion object {
        const val PROPERTY = "log4j.configurationFile"
        private const val LOG4J = "org.apache.logging.log4j:log4j-core"

        /** The minor versions of log4j 2 in which a pattern may say `{nolookups}`, a property switches lookups off, and they are off. */
        private const val NO_LOOKUPS_IN = 7
        private const val SWITCH_IN = 10
        private const val CURED_IN = 15

        /**
         * [leavesMessages] where the pattern can be told to write a message as it came. Before that a line with a lookup in it
         * is dropped, as Mojang's configuration does.
         */
        fun config(leavesMessages: Boolean, debugLog: Boolean): String {
            val line = "[%d{HH:mm:ss}] [%t/%level] [%logger]: %msg" + (if (leavesMessages) "{nolookups}" else "") + "%n"
            // The policy by time takes its period from the date in the archive's name, and without one the file is not opened at all.
            val latest = """
        <RollingRandomAccessFile name="File" fileName="logs/latest.log" filePattern="logs/%d{yyyy-MM-dd}-%i.log.gz">
            <PatternLayout pattern="$line"/>
            <Policies>
                <TimeBasedTriggeringPolicy/>
                <OnStartupTriggeringPolicy/>
            </Policies>
        </RollingRandomAccessFile>"""
            val debug = if (!debugLog) "" else """
        <RollingRandomAccessFile name="Debug" fileName="logs/debug.log" filePattern="logs/debug-%i.log.gz">
            <PatternLayout pattern="$line"/>
            <Policies>
                <OnStartupTriggeringPolicy/>
                <SizeBasedTriggeringPolicy size="200MB"/>
            </Policies>
            <DefaultRolloverStrategy max="5" fileIndex="min"/>
        </RollingRandomAccessFile>"""
            // The game does more work where its own loggers say debug is on, so Forge keeps them at info beside its debug log.
            val gameLoggers = if (!debugLog) "" else """
        <Logger name="net.minecraft" level="info"/>
        <Logger name="com.mojang" level="info"/>"""
            val lookups = if (leavesMessages) "" else """
                <RegexFilter regex="(?s).*\$\{[^}]*\}.*" onMatch="DENY" onMismatch="NEUTRAL"/>"""
            return """<?xml version="1.0" encoding="UTF-8"?>
<Configuration status="WARN">
    <Appenders>
        <Console name="SysOut" target="SYSTEM_OUT">
            <PatternLayout pattern="$line"/>
        </Console>$latest$debug
    </Appenders>
    <Loggers>$gameLoggers
        <Root level="${if (debugLog) "debug" else "info"}">
            <filters>
                <MarkerFilter marker="NETWORK_PACKETS" onMatch="DENY" onMismatch="NEUTRAL"/>$lookups
            </filters>
            <AppenderRef ref="SysOut" level="info"/>
            <AppenderRef ref="File" level="info"/>${if (debugLog) "\n            <AppenderRef ref=\"Debug\"/>" else ""}
        </Root>
    </Loggers>
</Configuration>
"""
        }
    }
}
