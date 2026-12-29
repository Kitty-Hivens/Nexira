package dev.hivens.catalogue.api

import kotlinx.serialization.Serializable

/**
 * A project of a source: a mod, a resource pack or a shader, by the source's id and the project's id there. Two sources
 * may both have a project under one id, so neither half names one alone.
 */
@Serializable
data class ProjectRef(val source: String, val id: String)

/** A pack of a source: the source's id and the pack's id there. */
@Serializable
data class CataloguePackRef(val origin: String, val packId: String)

/**
 * One build of a project. [versionNumber] rides along because whoever opens the build has it, and a trail naming the
 * page needs it before anything is read.
 */
@Serializable
data class CatalogueBuildRef(val versionId: String, val versionNumber: String)
