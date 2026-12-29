package com.pingback.core.model

import java.security.MessageDigest

object NotificationKeyHasher {
    /**
     * Produces a stable SHA-256 hex identifier for a notification key so any
     * vendor-specific text embedded in a StatusBarNotification tag is never
     * persisted directly in the local database or logs.
     */
    fun hashKey(rawKey: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(rawKey.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (byte in digest) {
                append(HEX[(byte.toInt() ushr 4) and 0x0F])
                append(HEX[byte.toInt() and 0x0F])
            }
        }
    }

    private const val HEX = "0123456789abcdef"
}
