package dev.hivens.config

/**
 * What is left of the launcher's constants after its identity went to the application information
 * module, each waiting for the module that owns it: the upstream's name for the SmartyCraft sign-in,
 * the repository for the update. Nothing here is sent on the wire.
 */
object Branding {
    /**
     * Upstream service name. Flows to the Minecraft client as
     * `-Dminecraft.launcher.brand`, and substitutes into localized
     * "An unofficial launcher for..." copy in the About screen.
     */
    const val UPSTREAM_NAME = "smartycraft"

    /** GitHub `owner/repo` slug. Centralized so a fork doesn't grep across UI for hard-coded URLs. */
    const val REPO_SLUG = "Kitty-Hivens/Nexira"

    val REPO_URL get() = "https://github.com/$REPO_SLUG"
    val ISSUE_NEW_URL get() = "$REPO_URL/issues/new"
}
