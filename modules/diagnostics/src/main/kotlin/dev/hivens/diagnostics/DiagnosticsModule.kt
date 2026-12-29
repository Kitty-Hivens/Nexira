package dev.hivens.diagnostics

import dev.hivens.system.api.SystemApi
import dev.hivens.app.files.api.AppFiles
import dev.hivens.app.files.api.AppFilesApi
import dev.hivens.app.information.api.AppInformationApi
import dev.hivens.core.api.interfaces.ISettingsService
import dev.hivens.diagnostics.api.DiagnosticBundle
import dev.hivens.diagnostics.api.DiagnosticsApi
import dev.hivens.diagnostics.api.DiagnosticsFolders
import dev.hivens.diagnostics.api.DiagnosticsKeys
import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.I18nKeys
import dev.hivens.module.ApiVersion
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleStrings
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelContext
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.command
import dev.hivens.scope.flowSource
import dev.hivens.scope.service
import dev.hivens.services.ScopeLevel
import dev.hivens.services.get
import dev.hivens.system.api.SystemKeys
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.nio.file.Path
import java.nio.file.Paths

/** The diagnostic bundle and the issue it is sent with. The report of a crash is [CrashFiles], which needs none of this. */
object DiagnosticsModule : CompiledModule {
    override val id: String = DiagnosticsApi.ID
    override val name: String = "diagnostics.name"
    override val strings: ModuleStrings = ModuleStrings.resources(DiagnosticsModule::class.java, DiagnosticsApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(DiagnosticsApi.ID to DiagnosticsApi.VERSION)

    // What the application is called, which every report names.
    override val requires: Map<String, ApiVersion> = mapOf(AppInformationApi.ID to AppInformationApi.VERSION)

    // Where the files are, which a phone's application answers itself with no module for it, and the language the person
    // fills an issue in, English without it.
    override val uses: Map<String, ApiVersion> = mapOf(SystemApi.ID to SystemApi.VERSION, AppFilesApi.ID to AppFilesApi.VERSION, I18nApi.ID to I18nApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(DiagnosticsKeysContribution)
}

object DiagnosticsKeysContribution : KeyContribution {
    override val id: String = "diagnostics.keys"
    override val label: String = "Diagnostics"

    private val log = LoggerFactory.getLogger(DiagnosticsModule::class.java)

    override fun declare(keys: ModuleKeys) {
        keys.service(ScopeLevel.App) { context -> Bundles(context.coroutineScope) }
        keys.source(DiagnosticsKeys.Folders, sample = { DiagnosticsFolders("", "") }) {
            val data = AppFiles.found.folder
            flowSource(MutableStateFlow(DiagnosticsFolders(logsIn(data).toString(), crashesIn(data).toString())))
        }
        keys.source(DiagnosticsKeys.Bundle, sample = { DiagnosticBundle() }) { app -> flowSource(app.services.get<Bundles>().state) }
        keys.command(DiagnosticsKeys.MakeBundle) { app ->
            val settings = app.services.get<ISettingsService>()
            command {
                app.services.get<Bundles>().make(
                    // Read as the bundle is made: recovery can switch one off while the launcher runs.
                    archive = {
                        BundleArchive.make(
                            data = AppFiles.found.folder,
                            switchedOff = settings.getSettings().disabledModules,
                            renderer = app.find(SystemKeys.RenderBackend)?.state?.value ?: "unknown",
                        )
                    },
                    made = { bundle -> app.findCommand(SystemKeys.OpenFolder)?.run(bundle.parent.toString()) },
                )
            }
        }
        keys.command(DiagnosticsKeys.ReportBundle) { app -> command { app.report() } }
    }

    private fun LevelContext.report() {
        val bundle = services.get<Bundles>().state.value.file ?: return
        val browser = findCommand(SystemKeys.OpenUrl)
        if (browser == null) {
            log.warn("Nothing here opens an address, so the issue about {} is not opened", bundle)
            return
        }
        findCommand(SystemKeys.CopyText)?.run(bundle)
        val spoken = find(I18nKeys.Words)?.state?.value?.strings(DiagnosticsApi.ID)
        browser.run(IssueUrls.bundle(Paths.get(bundle)) { key, args -> spoken?.text(key, *args) ?: english(key, args) })
    }

    /** The line where no language module is brought in. */
    internal fun english(key: String, args: Array<Any>): String =
        DiagnosticsModule.strings.tables["en"].orEmpty()[key].orEmpty().replace("{0}", args.firstOrNull()?.toString().orEmpty())
}

/**
 * The bundle being made and the last one made. For the app and not for a page: writing one goes on when the person leaves
 * the page that asked for it, and coming back finds how it stands.
 */
internal class Bundles(private val scope: CoroutineScope) {
    private val _state = MutableStateFlow(DiagnosticBundle())
    val state: StateFlow<DiagnosticBundle> = _state.asStateFlow()

    fun make(archive: () -> Path, made: (Path) -> Unit) {
        val before = _state.value
        if (before.making || !_state.compareAndSet(before, before.copy(making = true, failure = null))) return
        scope.launch(Dispatchers.IO) {
            runCatching(archive)
                .onSuccess { bundle ->
                    _state.value = DiagnosticBundle(file = bundle.toString())
                    made(bundle)
                }
                .onFailure { e ->
                    log.warn("The diagnostic bundle could not be made", e)
                    _state.update { it.copy(making = false, failure = e.message ?: e::class.simpleName) }
                }
        }
    }

    private companion object {
        val log = LoggerFactory.getLogger(Bundles::class.java)
    }
}
