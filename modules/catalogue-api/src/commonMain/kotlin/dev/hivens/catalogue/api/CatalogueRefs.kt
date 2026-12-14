package dev.hivens.catalogue.api

import kotlinx.serialization.Serializable

/** A pack of a source: the source's id and the pack's id there. */
@Serializable
data class CataloguePackRef(val origin: String, val packId: String)

/**
 * One build of a project. [versionNumber] rides along because whoever opens the build has it, and a trail naming the
 * page needs it before anything is read.
 */
@Serializable
data class CatalogueBuildRef(val versionId: String, val versionNumber: String)
