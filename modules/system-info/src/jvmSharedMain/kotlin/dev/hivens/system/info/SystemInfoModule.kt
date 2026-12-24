package dev.hivens.system.info

import dev.hivens.machine.HostSystem
import dev.hivens.machine.SystemHardware
import dev.hivens.machine.SystemMemory
import dev.hivens.system.api.HostSystemKeys
import dev.hivens.system.api.MachineFacts
import dev.hivens.system.api.ProcessorFacts
import dev.hivens.system.api.SystemApi
import dev.hivens.module.api.CompiledModule
import dev.hivens.scope.KeyContribution
import dev.hivens.module.api.ModuleContribution
import dev.hivens.scope.ModuleKeys
import dev.hivens.module.api.ModuleStrings
import dev.hivens.scope.flowSource
import dev.hivens.module.ApiVersion
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory

/**
 * The system the launcher runs on, as the application carries it: compiled in. It answers the machine's facts
 * ([HostSystemKeys.Facts]) and what the system does for a module ([SystemDoors]) of the system API, which the host offers.
 */
object SystemInfoModule : CompiledModule {
    const val ID: String = "nexira.system.info"

    override val id: String = ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(SystemInfoModule::class.java, ID)
    override val requires: Map<String, ApiVersion> = mapOf(SystemApi.ID to SystemApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(SystemInfoKeys, SystemDoors())

    private const val NAME = "system.info.name"
}

/** [HostSystemKeys.Facts], read once a run, the first time something asks, and off the thread that asks. */
object SystemInfoKeys : KeyContribution {
    override val id: String = "system.info.keys"
    override val label: String = "System information"

    override fun declare(keys: ModuleKeys) {
        keys.source(HostSystemKeys.Facts, sample = ::sampleFacts) { app -> flowSource(factsReadOff(app.coroutineScope)) }
    }

    private fun sampleFacts() = MachineFacts("Linux 6.0 (amd64)", "27", "BellSoft", 16384, 4096, ProcessorFacts(8, 16, 800, 4800))
}

/** Asks the system, which reads files under /proc and /sys. Not for the main thread. */
internal fun readFacts(): MachineFacts {
    val host = HostSystem.info
    val cpu = SystemHardware.cpu
    return MachineFacts(
        os = host.os,
        javaVersion = host.javaVersion,
        javaVendor = host.javaVendor,
        ramMb = SystemMemory.totalPhysicalMbOrNull() ?: 0,
        swapMb = SystemHardware.swapTotalMb,
        cpu = ProcessorFacts(cpu.physicalCores, cpu.logicalThreads, cpu.minMhz, cpu.maxMhz),
    )
}

/**
 * The facts as a value that starts unknown and is filled in by [read] on [io]. The source is made the first time a
 * card asks, which is in the middle of laying a page out on the main thread, and reading the files there stalled it.
 * A read that fails leaves the facts unknown.
 */
internal fun factsReadOff(
    scope: CoroutineScope,
    io: CoroutineDispatcher = Dispatchers.IO,
    read: () -> MachineFacts = ::readFacts,
): StateFlow<MachineFacts> {
    val facts = MutableStateFlow(MachineFacts.unknown(Runtime.getRuntime().availableProcessors()))
    scope.launch(io) {
        runCatching(read)
            .onSuccess { facts.value = it }
            .onFailure { LoggerFactory.getLogger("SystemInfo").warn("The machine's facts could not be read", it) }
    }
    return facts
}
