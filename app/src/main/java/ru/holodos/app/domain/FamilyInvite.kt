package ru.holodos.app.domain

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

data class FamilyInvite(val token: String, val tokenHash: String)

object FamilyInviteGenerator {
    private val random = SecureRandom()

    fun create(): FamilyInvite {
        val bytes = ByteArray(32).also(random::nextBytes)
        val token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
        return FamilyInvite(token, hash(token))
    }

    fun verify(token: String, expectedHash: String): Boolean {
        val actual = hash(token).toByteArray()
        val expected = expectedHash.toByteArray()
        return actual.size == expected.size && MessageDigest.isEqual(actual, expected)
    }

    private fun hash(token: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(token.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}

