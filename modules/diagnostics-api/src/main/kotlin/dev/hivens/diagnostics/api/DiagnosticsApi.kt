package dev.hivens.diagnostics.api

import dev.hivens.module.ApiVersion
import dev.hivens.scope.CommandKey
import dev.hivens.scope.SourceKey
import dev.hivens.services.ScopeLevel

/** The diagnostics API: the bundle a person sends with a report ([DiagnosticsKeys]), and the report of a crash ([CrashReports]). */
object DiagnosticsApi {
    const val ID: String = "nexira.diagnostics"

    /** A minor step only adds, a major step removes or changes. Equal to the `nexira.diagnosticsApi` Gradle property. */
    val VERSION: ApiVersion = ApiVersion(1, 0)
}

/** The diagnostics keys, at app level. */
object DiagnosticsKeys {
    const val FOLDERS_ID: String = "diagnostics.folders"
    const val BUNDLE_ID: String = "diagnostics.bundle"
    const val MAKE_BUNDLE_ID: String = "diagnostics.bundle.make"
    const val REPORT_BUNDLE_ID: String = "diagnostics.bundle.report"

    val Folders: SourceKey<DiagnosticsFolders> = SourceKey(FOLDERS_ID, ScopeLevel.App)

    /** The bundle made in this run, if any. */
    val Bundle: SourceKey<DiagnosticBundle> = SourceKey(BUNDLE_ID, ScopeLevel.App)

    /**
     * Gathers the logs, the crash reports, the last actions and what the machine is into one ZIP in the data folder, with
     * secrets and the home folder's name taken out, and shows the folder. Does nothing while one is being made.
     */
    val MakeBundle: CommandKey<Unit> = CommandKey(MAKE_BUNDLE_ID, ScopeLevel.App)

    /**
     * Opens a new issue about the last bundle in the browser, with the bundle's path on the clipboard for the person to
     * attach it. Does nothing where none was made.
     */
    val ReportBundle: CommandKey<Unit> = CommandKey(REPORT_BUNDLE_ID, ScopeLevel.App)
}

/** Where the launcher writes its logs and its crash reports, as platform paths. */
data class DiagnosticsFolders(val logs: String, val crashes: String)

/** [file] is the last one made and [failure] why the last attempt made none, an exception's own words. */
data class DiagnosticBundle(val making: Boolean = false, val file: String? = null, val failure: String? = null)
