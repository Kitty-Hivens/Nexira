package dev.hivens.ui.widgets.modules

import dev.hivens.ui.launcherServices
import dev.hivens.ui.layout.DocumentStore
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.InterfaceDocument
import dev.hivens.services.LevelServices
import dev.hivens.services.LevelServicesHost
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.services.find
import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import dev.hivens.widget.model.StandardDocument
import kotlinx.coroutines.Dispatchers
import java.nio.file.Files
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.reflect.KClass
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.test.assertSame

/** The document is handed to the modules that declare they depend on the kernel's document API, and to no other. */
class InterfaceDocumentOfferTest {

    private val dir = Files.createTempDirectory("interface-document-offer")
    private val document = DocumentStore(dir.resolve("interface.json"), { StandardDocument.load() })

    @OptIn(ExperimentalPathApi::class)
    @AfterTest
    fun tearDown() = dir.deleteRecursively()

    private class Module(override val id: String, override val uses: Map<String, ApiVersion> = emptyMap()) : CompiledModule {
        override val name = id
        override val contributions: List<ModuleContribution> = emptyList()
    }

    private val arranger = Module("test.arranger", uses = mapOf(InterfaceDocument.API to InterfaceDocument.VERSION))
    private val stranger = Module("test.stranger")

    /** The host's own services: the document and nothing else. */
    private inner class Host : LevelServicesHost {
        override val services: LevelServices = object : LevelServices {
            @Suppress("UNCHECKED_CAST")
            override fun <T : Any> find(type: KClass<T>): T? = (document as Any).takeIf { type == InterfaceDocument::class } as T?
            override fun <T : Any> get(type: KClass<T>): T = find(type) ?: throw NoSuchElementException(type.qualifiedName)
        }
        override fun child(level: ScopeLevel): LevelServicesHost = this
        override fun close() = Unit
    }

    @Test
    fun `a module that depends on the document API is handed the document, and one that does not is handed none`() {
        val services = launcherServices(listOf(arranger, stranger), dir)
        val app = services.host(Host(), Dispatchers.Unconfined)
        assertSame(document, services.viewOf(app, arranger.id).find<InterfaceDocument>())
        assertNull(services.viewOf(app, stranger.id).find<InterfaceDocument>(), "a module that arranges nothing cannot rewrite the interface")
        assertNull(app.services.find<InterfaceDocument>(), "nor can a widget")
        app.close()
    }
}
