package com.example.util

import java.security.MessageDigest
import java.security.SecureRandom
import java.text.NumberFormat
import java.util.Locale

object SecurityUtils {
    private val chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val random = SecureRandom()

    fun sha256(input: String): String {
        if (input.isEmpty()) return ""
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    fun generateInviteCode(length: Int = 8): String {
        return buildString {
            repeat(length) {
                append(chars[random.nextInt(chars.length)])
            }
        }
    }

    fun sanitizeId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "").take(64)
    }
}

fun formatEtb(amount: Double, isAmharic: Boolean = false): String {
    val formatter = NumberFormat.getNumberInstance(Locale.US).apply {
        minimumFractionDigits = if (amount % 1.0 == 0.0) 0 else 2
        maximumFractionDigits = 2
    }
    val num = formatter.format(amount)
    return if (isAmharic) "$num ብር" else "$num ETB"
}
