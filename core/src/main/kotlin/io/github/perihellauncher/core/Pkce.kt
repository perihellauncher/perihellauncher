// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.core

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

/**
 * Proof Key for Code Exchange (RFC 7636): lets an app on the phone sign in to a service
 * without a secret. The verifier stays on the phone; only its hash goes in the sign-in link.
 */
object Pkce {
    private val random = SecureRandom()
    private val encoder = Base64.getUrlEncoder().withoutPadding()

    /** 64 random characters from the allowed set (43 to 128 are allowed). */
    fun verifier(): String = encoder.encodeToString(ByteArray(48).also(random::nextBytes))

    /** The S256 challenge for [verifier]. */
    fun challenge(verifier: String): String =
        encoder.encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    /** A random value that ties the answer of the service to this sign-in. */
    fun state(): String = encoder.encodeToString(ByteArray(16).also(random::nextBytes))
}
