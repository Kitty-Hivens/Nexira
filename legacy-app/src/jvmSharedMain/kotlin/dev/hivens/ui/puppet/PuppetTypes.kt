package dev.hivens.ui.puppet

import kotlinx.serialization.Serializable

/**
 * Wire format for the puppet HTTP API. Flat shape (no polymorphic
 * sealed hierarchy) so curl clients can pluck fields with `jq` without
 * needing to know Kotlin serialization quirks like class discriminators.
 *
 * [kind] is the discriminator: "click" | "field" | "toggle". Depending
 * on [kind], either [value] (field) or [boolValue] (toggle) carries the
 * current widget state; for "click" both are null.
 *
 * The request/response types below are read only by `RealPuppetServer`, which
 * lives in `desktopPuppetMain` and joins the compilation only under
 * `-PauraPuppetPort=N` -- so an IDE indexing the default source set alone
 * reports every one of them as unused. They are not.
 */
@Serializable
internal data class PuppetElement(
    val id: String,
    val kind: String,
    val value: String? = null,
    val boolValue: Boolean? = null,
    val enabled: Boolean = true,
)

@Serializable
internal data class PuppetSnapshot(
    val screen: String,
    val elements: List<PuppetElement>,
)

/** What [PuppetRegistry] holds now, in the wire format. */
internal fun PuppetRegistry.Snapshot.wire(): PuppetSnapshot =
    PuppetSnapshot(screen, elements.map { PuppetElement(it.id, it.kind, it.value, it.boolValue, it.enabled) })

@Serializable
internal data class ScreenResponse(val screen: String)

@Serializable
internal data class PuppetOk(val ok: Boolean = true)

@Serializable
internal data class PuppetError(val error: String)

@Serializable
internal data class ClickRequest(val id: String)

@Serializable
internal data class SetFieldRequest(val id: String, val value: String)

@Serializable
internal data class SetToggleRequest(val id: String, val value: Boolean)
