package hivens.ui.screens

import hivens.ui.identity.ClanRoleProvider
import hivens.ui.identity.DefaultSkinProvider
import hivens.ui.identity.SkinLibrary
import hivens.ui.identity.SkinManager
import hivens.ui.utils.PreferenceWriter
import hivens.core.security.SslBypassStore
import androidx.compose.runtime.Composable
import hivens.core.api.interfaces.IJavaManager
import hivens.core.api.interfaces.IMirrorPackClient
import hivens.core.api.interfaces.IPackRepository
import hivens.core.api.interfaces.ISettingsService
import hivens.core.launch.InstanceWorkRegistry
import hivens.core.smrt.ModIconResolver
import hivens.core.update.PackUpdateStatusHub
import hivens.core.update.PackUpdater
import hivens.launcher.PackImportService
import hivens.launcher.PackInstallService
import hivens.launcher.PackOperationService
import hivens.launcher.ProfilerProfileStore
import hivens.launcher.imports.LocalPackCreator
import hivens.launcher.instance.InstanceContentScanner
import hivens.launcher.instance.InstanceContentUpdater
import hivens.launcher.instance.InstanceSizeService
import hivens.launcher.instance.PackInstanceService
import hivens.launcher.launch.LauncherController
import hivens.launcher.launch.RunningPackSource
import hivens.launcher.modrinth.ModrinthClient
import hivens.launcher.platform.PlatformPaths
import hivens.launcher.runtime.RuntimeProvisioner
import hivens.launcher.sources.PackArtResolver
import hivens.launcher.sources.SourceWorks
import hivens.ui.activity.SelectionRegistry
import hivens.ui.notifications.IndicationCenter
import hivens.ui.screens.library.content.ContentIconStore
import hivens.ui.widgets.Sources
import hivens.widget.api.rememberScopedSource
import hivens.widget.api.valueOrNull
import kotlinx.coroutines.CoroutineScope
import kotlin.reflect.KClass

/**
 * What the screens of packs are made from: the library, a pack's page, its settings, builds and content, the launch
 * control and the pictures of packs. One for the app, the composition root of those screens, which they read through
 * [Sources.PackScreens] rather than the launcher's container, so where they are drawn decides nothing of what they are
 * made from. Each screen takes what it needs of it and no more, and each is resolved by [resolve] the first time a
 * screen takes it, so a test stands up only what the screen it draws takes.
 */
internal class PackScreens(resolve: (KClass<*>) -> Any) : ScreenRoot(resolve) {
    val repo: IPackRepository by lazy { get<IPackRepository>() }
    val paths: PlatformPaths by lazy { get<PlatformPaths>() }
    val controller: LauncherController by lazy { get<LauncherController>() }
    val appScope: CoroutineScope by lazy { get<CoroutineScope>() }
    val updater: PackUpdater by lazy { get<PackUpdater>() }
    val operations: PackOperationService by lazy { get<PackOperationService>() }
    val mirror: IMirrorPackClient by lazy { get<IMirrorPackClient>() }
    val modIcons: ModIconResolver by lazy { get<ModIconResolver>() }
    val hub: PackUpdateStatusHub by lazy { get<PackUpdateStatusHub>() }
    val instances: PackInstanceService by lazy { get<PackInstanceService>() }
    val sizes: InstanceSizeService by lazy { get<InstanceSizeService>() }
    val work: InstanceWorkRegistry by lazy { get<InstanceWorkRegistry>() }
    val sources: SourceWorks by lazy { get<SourceWorks>() }
    val profiles: ProfilerProfileStore by lazy { get<ProfilerProfileStore>() }
    val settings: ISettingsService by lazy { get<ISettingsService>() }
    val java: IJavaManager by lazy { get<IJavaManager>() }
    val scanner: InstanceContentScanner by lazy { get<InstanceContentScanner>() }
    val contentUpdater: InstanceContentUpdater by lazy { get<InstanceContentUpdater>() }
    val modrinth: ModrinthClient by lazy { get<ModrinthClient>() }
    val contentIcons: ContentIconStore by lazy { get<ContentIconStore>() }
    val imports: PackImportService by lazy { get<PackImportService>() }
    val installs: PackInstallService by lazy { get<PackInstallService>() }
    val creator: LocalPackCreator by lazy { get<LocalPackCreator>() }
    val provisioner: RuntimeProvisioner by lazy { get<RuntimeProvisioner>() }
    val running: RunningPackSource by lazy { get<RunningPackSource>() }
    val art: PackArtResolver by lazy { get<PackArtResolver>() }
    val indications: IndicationCenter by lazy { get<IndicationCenter>() }
    val selections: SelectionRegistry by lazy { get<SelectionRegistry>() }
}

/** The screens of packs' root, which only the launcher's own composition answers. */
@Composable
internal fun packScreens(): PackScreens =
    checkNotNull(rememberScopedSource(Sources.PackScreens).valueOrNull()) { "the screens of packs are drawn where nothing answers ${Sources.PackScreens.id}" }

/**
 * What one family of the launcher's screens is made from, each member resolved by [resolve] the first time a screen
 * takes it: the composition root of those screens, read through a host key rather than the launcher's container.
 */
internal abstract class ScreenRoot(private val resolve: (KClass<*>) -> Any) {
    protected inline fun <reified T : Any> get(): T = take(T::class) as T

    @PublishedApi
    internal fun take(type: KClass<*>): Any = resolve(type)
}

/** What the settings screens are made from: the launcher's settings, the writer its choices go through, the certificates. */
internal class SettingsScreens(resolve: (KClass<*>) -> Any) : ScreenRoot(resolve) {
    val settings: ISettingsService by lazy { get<ISettingsService>() }
    val preferences: PreferenceWriter by lazy { get<PreferenceWriter>() }
    val paths: PlatformPaths by lazy { get<PlatformPaths>() }
    val bypasses: SslBypassStore by lazy { get<SslBypassStore>() }
    /** The app's scope: work a screen starts outlives the screen. */
    val appScope: CoroutineScope by lazy { get<CoroutineScope>() }
}

/** What the profile and the wardrobe are made from: the skins, their library, the default skins and the clan roles. */
internal class ProfileScreens(resolve: (KClass<*>) -> Any) : ScreenRoot(resolve) {
    val skins: SkinManager by lazy { get<SkinManager>() }
    val library: SkinLibrary by lazy { get<SkinLibrary>() }
    val defaultSkins: DefaultSkinProvider by lazy { get<DefaultSkinProvider>() }
    val clanRoles: ClanRoleProvider by lazy { get<ClanRoleProvider>() }
    val paths: PlatformPaths by lazy { get<PlatformPaths>() }
    /** The app's scope: an upload or an apply outlives the screen that started it. */
    val appScope: CoroutineScope by lazy { get<CoroutineScope>() }
}

/** The settings screens' root, which only the launcher's own composition answers. */
@Composable
internal fun settingsScreens(): SettingsScreens =
    checkNotNull(rememberScopedSource(Sources.SettingsScreens).valueOrNull()) { "the settings are drawn where nothing answers ${Sources.SettingsScreens.id}" }

/** The profile's and the wardrobe's root, which only the launcher's own composition answers. */
@Composable
internal fun profileScreens(): ProfileScreens =
    checkNotNull(rememberScopedSource(Sources.ProfileScreens).valueOrNull()) { "the profile is drawn where nothing answers ${Sources.ProfileScreens.id}" }
