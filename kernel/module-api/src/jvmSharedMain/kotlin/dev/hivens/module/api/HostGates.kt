package dev.hivens.module.api

/**
 * The names the host hands out its own dangerous services under. A module is handed them only where it declares the
 * name, the way it declares an API, and a module that declares neither is handed neither.
 *
 * **These are gates, not APIs, and nothing else should be built on them.** An API names a subject, publishes packages
 * a module compiles against, and moves a version when its contract changes. Each name here publishes nothing and sits
 * at one version, because there is no contract for a version to describe. They are here because the host still holds
 * these capabilities itself, and each goes when its domain becomes a module with an API of its own.
 *
 * There were four such names, and two were the slop this is the remainder of. One stood for the launcher's
 * whole backend and handed over thirty-seven concrete classes, which is the shape the root build's boundary rule
 * refuses one layer down, and the other stood for the host itself. Both are gone: what the backend offers is offered
 * outright, since a module that cannot name a class cannot ask for it and the build already decides which classes a
 * module can name.
 *
 * The one that remains does something the build cannot. It keeps a module that declared nothing from reaching
 * credentials it could still name. `JarModuleKeysTest` holds a prying jar to reaching none of them, with its code
 * standing where a real jar's could not reach at all, so the gate is the second defence behind package visibility
 * rather than the only one. The third, the launcher's own install, went when the update became a module that keeps
 * its sets in the folder it claims and restarts through the host's system action.
 */
object HostGates {
    /**
     * Everything that acts with a person's credentials: the account store, the sign-in providers and their registry,
     * the channel that follows the certificate the person let through, and the skin upload that signs with the
     * session.
     */
    const val SECRETS: String = "nexira.host.auth"
}
