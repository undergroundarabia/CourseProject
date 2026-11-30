package ru.holodos.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilyInviteGeneratorTest {
    @Test
    fun `invite tokens are random long and stored as hashes`() {
        val first = FamilyInviteGenerator.create()
        val second = FamilyInviteGenerator.create()

        assertTrue(first.token.length >= 40)
        assertNotEquals(first.token, second.token)
        assertNotEquals(first.token, first.tokenHash)
        assertTrue(FamilyInviteGenerator.verify(first.token, first.tokenHash))
        assertFalse(FamilyInviteGenerator.verify(second.token, first.tokenHash))
    }
}

