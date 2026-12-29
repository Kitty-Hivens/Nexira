package dev.hivens.widget.api

import dev.hivens.scope.CommandKey
import dev.hivens.scope.CommandRegistry
import dev.hivens.scope.Command
import dev.hivens.scope.DataSource
import dev.hivens.scope.KeyContribution
import dev.hivens.scope.LevelContext
import dev.hivens.scope.LocalCommandRegistry
import dev.hivens.scope.LocalSourceRegistry
import dev.hivens.scope.ModuleKeys
import dev.hivens.scope.ScopedSource
import dev.hivens.scope.SourceKey
import dev.hivens.scope.SourceRegistry
import dev.hivens.scope.BootAnswers
import dev.hivens.scope.BootValues
import dev.hivens.scope.LevelScope
import dev.hivens.scope.PageLevels
import dev.hivens.scope.bootAnswers
import dev.hivens.module.api.BootFiles
import dev.hivens.module.api.ModuleContribution
import dev.hivens.module.api.ModuleSetting
import dev.hivens.module.api.ModuleValues
import dev.hivens.module.api.BootContext
import dev.hivens.module.api.BringIn
import dev.hivens.module.api.CompiledModule
import dev.hivens.module.api.HostFiles
import dev.hivens.module.api.ModuleList
import dev.hivens.module.api.ModuleStrings
import dev.hivens.module.api.TakenContribution
import dev.hivens.module.api.TakenContributions
import dev.hivens.services.ContributedServices
import dev.hivens.services.ServiceContext
import dev.hivens.services.SettingsDomain

/**
 * The widget ABI a build speaks.
 *
 * A widget compiled into a jar carries calls into compose-runtime with the
 * calling convention its compiler generated: a Composer parameter, change flags,
 * group keys. None of that is stable across Compose versions, so a module built
 * against one launcher can fail to link against the next, or -- worse -- link and
 * misbehave. There is no compatibility to be had here, only an honest refusal.
 *
 * So a loadable module declares the version it was built against and the loader
 * refuses anything else, saying so. Bump this whenever the kernel's shape or the
 * Compose runtime under it changes in a way a compiled module would notice: the
 * ABI dumps of :widget-api and :widget-model change with every such change, and a
 * changed dump is the cue. The module builds stamp their manifests from the
 * `nexira.widgetApi` Gradle property, which a test holds equal to this.
 *
 * 2: source and command keys gained a level, so their constructors changed.
 * 3: a module declares settings domains through its keys, and [ModuleStrings] carries a
 *    module's words for the language module instead of looking them up. A theme a module
 *    brings is the themes module's contribution, `dev.hivens.themes.api.ThemeContribution`, and
 *    no longer the kernel's, and a module compiled in declares the kinds of contribution its
 *    API adds ([CompiledModule.contributionKinds]). [SettingsDomain.imported] is handed the
 *    value a domain holds, so taking a choice back from the former settings file keeps what
 *    that file never held. The host hands the modules it trusts what the modules brought in
 *    contribute of the kinds the compiled modules take, compiled modules' contributions
 *    among them ([TakenContributions], [TakenContribution]): the catalogue module's sources
 *    reach it that way. A trusted module's service maker gets another module's view of a
 *    level's services (`ServiceContext.servicesOf`), to run that module's code with what
 *    that module may use. A module compiled in answers some of its app sources before the
 *    host is up ([BootAnswers], [BootContext], [BootValues]), and
 *    makes what it owns from the host's data directory ([HostFiles]), naming a file of its
 *    own a newer build wrote in its own words, and the words every owner ships
 *    (`TakenWords`), both host services. Before the host is up it is handed what the modules
 *    compiled in carry of the kinds they take as well ([BootContext.services]), for the look
 *    manager to open the window the launcher boots in with the providers the choice names,
 *    and another compiled module's view of that context (`BootContext.ofModule`), the twin of
 *    `ServiceContext.servicesOf`, to run that module's code with that module's settings. Once
 *    the host is up, a trusted module brings in a compiled module the document does not name
 *    ([BringIn]), a host service, and a key registered while the levels live is read again by
 *    whoever found it missing.
 *    A module compiled in ships its words as files the way a jar does and reads them with
 *    [ModuleStrings.resources], in the languages the launcher ships
 *    ([ModuleStrings.SHIPPED_LANGUAGES]), through the reader the loader uses for a jar's
 *    ([ModuleStrings.read]).
 *    A module compiled in brings widgets of its own, and every
 *    composition answers the kernel's own keys for its history and moving it, whose entries are
 *    configs with the values their pages read. A level stands under its owner whatever the
 *    owner's kind ([LevelScope.child]).
 *    A settings domain may answer the value a launcher's first start opens on
 *    ([SettingsDomain.firstRun]), which the host writes into the domain's file then.
 *    A widget's arrival is told whether the node itself names its character ([WidgetEntrance]),
 *    since a value the node names is played as set whatever the look holds still.
 *    A module says what it does not run without and what it only uses ([CompiledModule.requires],
 *    [CompiledModule.uses], [MANIFEST_REQUIRES], [MANIFEST_USES]), offers itself by its id where
 *    it states a version, and a jar publishes APIs of its own ([MANIFEST_PROVIDES]). What a module
 *    requires is brought in with it, where [MANIFEST_REQUIRES] named only what had to be carried.
 * 4: pages and their history are not the kernel's. What is shown, the values a page reads and the
 *    history's keys moved to the pages and history APIs (`dev.hivens.pages.api`, `dev.hivens.history.api`),
 *    and a composition answers its name, the config it starts on, its configs and the config it
 *    draws ([CompositionKeys]) and the windows it owns. The host answers how often the interface
 *    started over after a crash ([RecoveryKeys.Restarts]). A level made per key answers a key with
 *    the value it was asked for with ([PageLevels.levelFor]).
 *    Every module has the same rights, compiled in or a jar: no module is trusted with the host's own
 *    services, so `hostService`, `ServiceContext.hostServices`, `ServiceContext.servicesOf` and
 *    `BootContext.ofModule` are gone. What the host offers it offers to every module alike
 *    ([ContributedServices.expose], [ContributedServices.exposeFor]), [TakenContributions] and [BringIn]
 *    among it, and a module finds there the kinds of contribution it takes, each carrying what its own module
 *    sees ([TakenContribution.services], [TakenContribution.boot]), which it is opened with. Whoever arranges
 *    a composition hooks into how its slots are drawn ([Arrangement], [CompositionKeys.Arrangement],
 *    [LocalArranging]), and a press nothing took is the window's input (`InputEvent.Button.at`).
 *    What a module sees of another's services follows what it declared it depends on
 *    ([ContributedServices.see]), and a widget sees none. A module may not declare a service the host
 *    offers itself, and a host that runs a module over a stand-in of its own says so
 *    ([ContributedServices.standIn]). The kernel says what the document is to a module that arranges it
 *    ([InterfaceDocument]) and what it may do to the widgets' state ([WidgetStates]), and what the module
 *    list is to a module that manages the modules ([ModuleList]), each handed only to a module that
 *    declares its API. The widgets' words ([WidgetWords]), a gallery's pictures ([WidgetPreviewer]) and
 *    the room a composition's content stands in (`CompositionKeys.ContentPane`) are the kernel's, the
 *    surface renderer of the day said what opacity it drew a plane at,
 *    and a window's state says whether it can wear a frame of its own (`WindowState.framesItself`).
 * 5: the services a level carries are the kernel's own module, `dev.hivens.services`, apart from Compose, so the
 *    engine declares its services there the way a module does: [dev.hivens.services.LevelServices],
 *    [dev.hivens.services.LevelServicesHost], [ServiceContext], [ContributedServices], the settings domains and
 *    their stores ([SettingsDomain], [dev.hivens.services.SettingsStores]) and the host marker
 *    ([dev.hivens.services.HostApi]) moved there from this package.
 * 6: the host and any module told the person something through the kernel, gone in 10. `PickedCopies` turns picked files into files on
 *    disk for any module, where it sat in one kit that modules outside it reached into.
 * 7: the kernel moved into the package dev.hivens, beside the domain the project has, so a module built for 6 finds
 *    none of its classes. A frame a module draws now SAYS where it can be grabbed (WindowKeys.Frame) instead of
 *    firing a move or a resize from a press: no windowing system offers "drag the window with this press", they ask
 *    where the frame is first and carry the drag out themselves.
 * 8: what a module IS left this kernel for `dev.hivens.module.api`, which knows nothing of widgets:
 *    [CompiledModule], [ModuleContribution], [ModuleStrings], [ModuleSetting], [ModuleValues], [ModuleList],
 *    [TakenContribution], [TakenContributions], [BringIn], [HostFiles], [BootContext] and [BootFiles] moved there,
 *    and the kernel stands on it. A widget is one of the things a module contributes, so a module no longer names
 *    the widgets it brings as a member of its own: it carries a [WidgetContribution], which the processor writes
 *    beside the registry it generates and a module compiled in makes with [widgetsOf]. The same for what it answers
 *    before the host is up, now [bootAnswers] among its contributions rather than a member. A jar names
 *    `dev.hivens.widget.api.WidgetContribution` in its services where it named `WidgetRegistry`. The kinds the
 *    kernel takes are [KernelContributions], where the module contract held them.
 *
 *    Where a value lives left this kernel too, for `dev.hivens.scope`: a level, what it hands a factory, the
 *    registries that say which keys exist, what a module declares into them, what it answers before the host is
 *    up, and every read a composition does. None of it named a widget, so none of it belonged here, and a module
 *    that answers keys and draws nothing no longer compiles against the slot renderer. The names went with it,
 *    since they were never about widgets either: [LevelScope] was WidgetScope, [SourceRegistry] was
 *    WidgetDataRegistry, [CommandRegistry] was WidgetCommandRegistry, [DataSource] was WidgetDataSource and
 *    [Command] was WidgetCommand, with [LocalSourceRegistry] and [LocalCommandRegistry] for their locals.
 *    [SourceKey], [CommandKey], [KeyContribution], [ModuleKeys], [LevelContext], [PageLevels], [BootAnswers],
 *    [BootValues], [ScopedSource] and the reads moved as they were. The scope tree itself,
 *    [dev.hivens.services.ScopeLevel], moved from the widget model to the services that answer in it.
 * 9: what a widget LOOKS like is the widget's own, so the plane this kernel used to paint around one is gone, the
 *    record and all. Out of the widget model: `SurfaceSpec` with its fill words, shape kinds, blur, shadow and
 *    border, and `WidgetInstance.surface`. Out of this kernel: `WidgetDescriptor.defaultSurface`,
 *    `drawsOwnSurface`, `resolveSurface`, `WidgetSurfaceRenderer` and its local, and the branch in the slot
 *    renderer that drew through it. A widget that wants a plane draws one in its own body with a component of the
 *    interface it is written for, which is what the eighteen widgets that painted their own already did, and the
 *    kernel places it, measures it and says when it arrives. `SurfaceInsets` stays as [dev.hivens.widget.model.Insets]:
 *    `Placement.padding` reserves room AROUND a widget and was never a surface's. A saved document that carries a
 *    plane still reads, since the reader ignores a key it does not know, and the plane is not drawn.
 * 10: what is no widget's left. A notice is told through the notices API (`dev.hivens.notices.api`), whose buttons are
 *    data, so `NoticeKeys`, `Notice`, `NoticeAction` and `NoticeSeverity` are gone. A screen effect and a field of
 *    particles are brought through the decor API (`dev.hivens.decor.api`), under their old names, and a jar names
 *    `nexira.decor`. Files are picked through the file picker API (`dev.hivens.filepicker.api`), where `FileRequest`,
 *    `PickedFile`, `FilePick`, `pickFiles` and `PickedCopies` moved and `WindowKeys.PickFiles` is `FilePickerKeys.Pick`.
 *    A window is the window API's (`dev.hivens.window.api`), and the one a widget is drawn in is `HostSystemKeys.Window`
 *    of the system API, so `WindowKeys`, `WindowState`, `WindowCapabilities` and `FramePart` are gone. What nothing in a
 *    window took is the window input API's (`dev.hivens.window.input.api`). `SystemKeys` moved to the system API,
 *    `TakenWords` to [dev.hivens.module.api.TakenWords], the content pane to the rails API as `RailsKeys.Content`, and how
 *    often the interface started over to the recovery API as `RecoveryKeys.Restarts`.
 *    [DerivedWidgets] is how a module makes widgets of what others bring, and
 *    [TakenContribution.moduleName] is what the person knows the module by. A module says who reads a service it
 *    declares ([dev.hivens.services.Offer]), so one that holds a secret stays its own.
 */
object WidgetApi {
    const val VERSION: Int = 10

    /** Jar manifest attribute carrying [VERSION]. */
    const val MANIFEST_VERSION = "Nexira-Widget-Api"

    /** Jar manifest attribute carrying the module's stable id. */
    const val MANIFEST_ID = "Nexira-Module-Id"

    /** Jar manifest attribute carrying the human-readable name. Optional. */
    const val MANIFEST_NAME = "Nexira-Module-Name"

    /**
     * Jar manifest attribute naming what the module does not run without, as
     * `id=major.minor` entries separated by commas (see [dev.hivens.module.ApiVersion.parseAll]):
     * the module APIs it was compiled against, and modules that offer themselves by their
     * id. Optional. What it names is brought in with it, and where one is not there, is
     * switched off or is in a version that does not serve the one named, the module waits
     * (see [dev.hivens.module.ModuleGraph]). The classes of an API it names are visible to it.
     */
    const val MANIFEST_REQUIRES = "Nexira-Module-Requires"

    /**
     * Jar manifest attribute naming what the module makes use of where it is there and runs
     * without, in the form of [MANIFEST_REQUIRES]. Optional. Nothing is brought in for it. The
     * classes of an API it names are visible to it where the API is there in a version that
     * serves, so the module asks before it touches them.
     */
    const val MANIFEST_USES = "Nexira-Module-Uses"

    /**
     * Jar manifest attribute carrying the module's own version, as `major.minor`. Optional: with
     * it the module offers itself by its id, so another can require it without an API of its own.
     */
    const val MANIFEST_MODULE_VERSION = "Nexira-Module-Version"

    /**
     * Jar manifest attribute naming the APIs the jar publishes for other modules to compile
     * against, in the form of [MANIFEST_REQUIRES]. Optional. Each needs its packages in
     * [MANIFEST_API_PACKAGES].
     */
    const val MANIFEST_PROVIDES = "Nexira-Module-Provides"

    /**
     * Jar manifest attribute naming the packages each API in [MANIFEST_PROVIDES] lives in, as
     * `id=package` entries separated by commas, an id once for each of its packages. What of the
     * jar a module that names the API is shown.
     */
    const val MANIFEST_API_PACKAGES = "Nexira-Module-Api-Packages"
}
