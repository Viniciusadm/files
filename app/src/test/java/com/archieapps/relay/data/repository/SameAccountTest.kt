package com.archieapps.relay.data.repository

import com.archieapps.relay.data.local.db.UserEntity
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SameAccountTest {
    private fun user(remoteId: String?, email: String) = UserEntity("local", remoteId, null, email, 0L)

    @Test
    fun comparesByIdWhenBothHaveOne() {
        assertTrue(isSameAccount(user("2", "antigo@example.com"), "2", "novo@example.com"))
        assertFalse(isSameAccount(user("2", "a@example.com"), "3", "a@example.com"))
    }

    @Test
    fun fallsBackToTheEmail() {
        assertTrue(isSameAccount(user(null, "a@example.com"), "2", "A@example.com"))
        assertFalse(isSameAccount(user(null, "a@example.com"), "2", "b@example.com"))
    }
}
