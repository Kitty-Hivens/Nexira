package hivens.console.api

import hivens.widget.model.ApiVersion

/**
 * The console API: what another module compiles against to show the game's console, read and change how it draws
 * what the game prints, and read and print to the console itself ([ConsoleKeys]). The console module answers the
 * console and offers the API, the host answers whether it is on screen and how it draws.
 */
object ConsoleApi {
    /** What a manifest names this API by, and what a document names the console module by to bring it in. */
    const val ID: String = "nexira.console"

    /**
     * The version of this API. A minor step only adds. A major step removes or changes a key or a value type. Module
     * builds stamp their manifests from the `nexira.consoleApi` Gradle property, which a test holds equal to this.
     *
     * 2.0: the console is a module of its own, which offers this API, so requiring it brings the module in.
     * [ConsoleKeys.Console] is the console itself, its lines, its input and its commands.
     */
    val VERSION: ApiVersion = ApiVersion(2, 0)
}
