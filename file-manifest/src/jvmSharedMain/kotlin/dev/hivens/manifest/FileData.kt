package dev.hivens.manifest

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * One file in a manifest: what it hashes to and how big it is.
 *
 * The same shape serves three readers, which is why it is here rather than with any of them: the launcher's own
 * release manifest, which hashes with [md5] and holds a downloaded file to [sha256], and a pack's installed
 * baseline, which hashes with [sha1] because that is what a source's manifest already carries. A field nobody
 * captured is empty rather than absent.
 */
@Serializable
data class FileData(
    @SerialName("md5")
    val md5: String = "",

    @SerialName("size")
    val size: Long = 0,

    /**
     * SHA-1 of the file, which is what a mirror or mrpack manifest already carries, so an install records it
     * for free and an update can diff what a build ships against what is on disk without re-hashing it.
     */
    @SerialName("sha1")
    val sha1: String = "",

    /**
     * SHA-256, the integrity gate the launcher's own update holds a downloaded or patched file to. Change
     * detection leans on the cheaper [sha1], and a tamper gate wants the stronger hash. Empty when not
     * captured, which a pack manifest never does.
     */
    @SerialName("sha256")
    val sha256: String = ""
)
