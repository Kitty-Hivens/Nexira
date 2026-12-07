package dev.hivens.auth.smartycraft

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * MD5 of [input]'s UTF-8 bytes, lowercase hex, or the empty string where the platform does not
 * carry the digest at all.
 *
 * Here because the SmartyCraft wire protocol is what hashes with it, and [Protocol] is where that
 * protocol's own constants live: the password it signs in with, the signature over a request, and
 * the checksums the server asks for and ignores. Not a general hashing helper, and not a choice
 * about what a digest should be. A file is proven with the transfers' own digests instead, which
 * are what the content is actually published with.
 */
fun md5(input: String): String = try {
    MessageDigest.getInstance("MD5")
        .digest(input.toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
} catch (_: Exception) {
    ""
}
