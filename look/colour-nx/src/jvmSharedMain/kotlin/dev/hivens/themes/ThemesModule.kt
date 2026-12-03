package dev.hivens.themes

import dev.hivens.i18n.api.FixedTranslations
import dev.hivens.i18n.api.I18nApi
import dev.hivens.i18n.api.Translations
import dev.hivens.i18n.api.Translator
import dev.hivens.look.colour.api.ColourApi
import dev.hivens.look.manager.api.LookApi
import dev.hivens.themes.api.ThemeContribution
import dev.hivens.themes.api.ThemeInputs
import dev.hivens.themes.api.ThemeMode
import dev.hivens.themes.api.ThemeSettings
import dev.hivens.themes.api.ThemesApi
import dev.hivens.themes.api.ThemesKeys
import dev.hivens.widget.api.BootAnswers
import dev.hivens.widget.api.BootContext
import dev.hivens.widget.api.BootValues
import dev.hivens.widget.api.CompiledModule
import dev.hivens.widget.api.HostFiles
import dev.hivens.widget.api.KeyContribution
import dev.hivens.widget.api.ModuleContribution
import dev.hivens.widget.api.ModuleKeys
import dev.hivens.widget.api.ModuleStrings
import dev.hivens.services.ServiceContext
import dev.hivens.services.SettingsDomain
import dev.hivens.services.SettingsStores
import dev.hivens.widget.api.TakenContributions
import dev.hivens.widget.api.command
import dev.hivens.services.find
import dev.hivens.widget.api.flowSource
import dev.hivens.services.get
import dev.hivens.widget.api.service
import dev.hivens.widget.model.ApiVersion
import dev.hivens.widget.model.ScopeLevel
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import org.slf4j.LoggerFactory

/**
 * The themes module as the application carries it: compiled in, and brought in by a document
 * that names [ThemesApi.ID].
 *
 * It makes its manager itself, as an app service over its settings domain and the theme file in
 * the host's data directory, and takes the themes other modules bring as the kind of contribution
 * its API declares. The window the launcher boots in is drawn before that, and asks [boot] for the
 * theme and the scheme, worked out from the same files the way the manager opens on them.
 *
 * It is also the nx provider of the look's colour axis ([NxColourProvider]): the look manager opens it
 * from the module's contributions, and brings the module in where the document does not name it.
 */
object ThemesModule : CompiledModule {
    override val id: String = ThemesApi.ID
    override val name: String = NAME
    override val strings: ModuleStrings = ModuleStrings.resources(ThemesModule::class.java, ThemesApi.ID)
    override val provides: Map<String, ApiVersion> = mapOf(ThemesApi.ID to ThemesApi.VERSION)

    // The API's own object lives in the API artifact's package, so the package is read off it.
    override val apiPackages: Map<String, Set<String>> = mapOf(ThemesApi.ID to setOf(ThemesApi::class.java.name.substringBeforeLast('.')))
    override val contributionKinds: List<Class<out ModuleContribution>> = listOf(ThemeContribution::class.java)
    override val uses: Map<String, ApiVersion> = mapOf(LookApi.ID to LookApi.VERSION, ColourApi.ID to ColourApi.VERSION, I18nApi.ID to I18nApi.VERSION)
    override val contributions: List<ModuleContribution> = listOf(ThemesKeysContribution, NxColourProvider)
    override val boot: BootAnswers = BootAnswers(::bootAnswer)

    private const val NAME = "themes.name"

    /** What the person is told the theme file as, when this session cannot write it. */
    internal const val FILE = "themes.file"
}

/**
 * What the person chose: the theme, the mode and whether the launcher is drawn dark, in
 * `themes.json` under the settings folder.
 *
 * Before the module existed the launcher kept the dark flag and the mode in its one settings
 * file, as `isDarkTheme`, `themeMode` and, older still, `themeFromWallpaper`. A build from before
 * then still reads them there, so every choice is written there too, and a choice such a build
 * made there is taken back (see [SettingsDomain.imported]), laid over what the domain holds. The
 * theme itself was never in that file, so taking the scheme back keeps the theme, and where nothing
 * names one here the one the theme file was left on is in use.
 */
object ThemesSettingsDomain : SettingsDomain<ThemeSettings>("themes", ThemeSettings.serializer()) {
    private const val DARK = "isDarkTheme"
    private const val MODE = "themeMode"
    private const val FROM_WALLPAPER = "themeFromWallpaper"

    override fun defaults(): ThemeSettings = ThemeSettings()

    /**
     * Dark, by the person's own switch rather than [ThemeMode.System], which would hand the first window
     * to the desktop. A launcher is opened to start a game, most often in the evening, and the light
     * scheme a stock Windows still ships with would otherwise put a white screen in front of that.
     * Following the system stays one click away and is kept once chosen: this only decides which way
     * the very first window opens.
     */
    override fun firstRun(): ThemeSettings = defaults().copy(mode = ThemeMode.Manual, dark = true)

    override fun imported(legacy: JsonObject, current: ThemeSettings?): ThemeSettings? {
        val dark = (legacy[DARK] as? JsonPrimitive)?.booleanOrNull
        val mode = (legacy[MODE] as? JsonPrimitive)?.contentOrNull
        val fromWallpaper = (legacy[FROM_WALLPAPER] as? JsonPrimitive)?.booleanOrNull
        if (dark == null && mode == null && fromWallpaper == null) return null
        val base = current ?: defaults()
        return base.copy(
            mode = if (mode == null && fromWallpaper == null) base.mode else legacyThemeMode(mode, fromWallpaper == true),
            dark = dark ?: base.dark,
        )
    }

    override fun mirrored(value: ThemeSettings): Map<String, JsonElement> = mapOf(
        DARK to JsonPrimitive(value.dark),
        MODE to JsonPrimitive(value.mode.name),
        FROM_WALLPAPER to JsonPrimitive(value.mode == ThemeMode.Wallpaper),
    )
}

/**
 * The keys in [ThemesKeys], answered over the module's own manager, and [ThemeInputs] behind
 * [ThemesKeys.TellWallpaper], which whatever shows a wallpaper tells what it shows, a backdrop say.
 */
object ThemesKeysContribution : KeyContribution {
    override val id: String = "themes.keys"
    override val label: String = "Themes"

    override fun declare(keys: ModuleKeys) {
        keys.settings(ThemesSettingsDomain, ThemesKeys.Settings, ThemesKeys.UpdateSettings)
        // The theme file a build from before the module still reads, where it reads it.
        keys.files(ThemeLibraryFile.FILE_NAME)
        keys.service(ScopeLevel.App, ::moduleManager)
        keys.source(ThemesKeys.Active, sample = { Themes.default }) { app -> flowSource(app.services.get<ThemeManager>().active) }
        keys.source(ThemesKeys.Offered, sample = { Themes.all }) { app -> flowSource(app.services.get<ThemeManager>().offered) }
        keys.source(ThemesKeys.Dark, sample = { true }) { app -> flowSource(app.services.get<ThemeManager>().dark) }
        keys.source(ThemesKeys.Mode, sample = { ThemeMode.Manual }) { app -> flowSource(app.services.get<ThemeManager>().mode) }
        keys.source(ThemesKeys.SystemSchemeAvailable, sample = { false }) { app ->
            flowSource(app.services.get<ThemeManager>().systemSchemeAvailable)
        }
        keys.command(ThemesKeys.Choose) { app -> command(app.services.get<ThemeManager>()::choose) }
        keys.command(ThemesKeys.SetDark) { app -> command(app.services.get<ThemeManager>()::setDark) }
        keys.command(ThemesKeys.SetMode) { app -> command(app.services.get<ThemeManager>()::setMode) }
        keys.service<ThemeInputs>(ScopeLevel.App) { context -> context.services.get<ThemeManager>() }
        keys.command(ThemesKeys.TellWallpaper) { app -> command(app.services.get<ThemeInputs>()::wallpaper) }
    }
}

/**
 * The module's manager for the app, over its settings domain and the theme file in the host's data
 * directory, written where the host writes. It names the themes modules bring in the words of the
 * language module where the document brings one in and it could start, and by their keys where not. A
 * theme file a newer build wrote is told to the host as the manager opens, under this module's own
 * word for it, so the person hears that what this session changes in it is not kept. From then on the
 * manager follows the system's colour scheme, which the module reads itself ([followSystemScheme]).
 *
 * The look manager's first pass makes it as the launcher starts, by opening the colour provider
 * ([NxColourProvider]), so the newer build's file is on record before the shell first looks.
 */
private fun moduleManager(context: ServiceContext): ThemeManager {
    val files = context.services.get<HostFiles>()
    val translations = wordsOrKeys(context)
    return ThemeManager(
        store        = context.services.get<SettingsStores>().of(ThemesSettingsDomain),
        file         = ThemeLibraryFile(files.claimed(ThemeLibraryFile.FILE_NAME), files::publish),
        translations = translations,
        scope        = context.coroutineScope,
        write        = files::write,
    ).also { manager ->
        if (manager.readOnly) files.newerBuild(files.claimed(ThemeLibraryFile.FILE_NAME), ThemesModule.FILE)
        context.services.find<TakenContributions>()?.let { taken -> manager.follow(taken.all, context.coroutineScope) }
        followSystemScheme(manager, systemSchemeReader(context), context.coroutineScope)
    }
}

/** The language module's words, or every key as itself where it is not brought in or could not make them. */
private fun wordsOrKeys(context: ServiceContext): Translations = try {
    context.services.find<Translations>()
} catch (e: Exception) {
    log.warn("The language module's words could not be had, so the themes modules bring are named by their keys", e)
    null
} ?: FixedTranslations(Translator.KEYS)

private val log = LoggerFactory.getLogger("dev.hivens.themes.Module")

/**
 * The theme and the scheme a window drawn before the host is up opens on: what the manager opens on,
 * from the module's own settings and theme file, read and not kept. The boot answer and the colour
 * provider's boot answers are both made of it.
 */
internal fun bootOpening(context: BootContext): ThemeOpening = ThemeManager.opening(
    settings = context.settings(ThemesSettingsDomain),
    stored   = ThemeLibraryFile(context.files.claimed(ThemeLibraryFile.FILE_NAME)) { _, _ -> }.load(),
)

/** The theme and the scheme the boot window is drawn in: what the manager opens on, from the same files. */
private fun bootAnswer(context: BootContext): BootValues {
    val opening = bootOpening(context)
    return BootValues.of {
        put(ThemesKeys.Active, opening.theme)
        put(ThemesKeys.Dark, opening.dark)
    }
}
