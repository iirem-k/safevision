package com.example.safevision

import com.example.safevision.ui.AuthUidVerifier
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AuthUidVerifierTest {
    @Test
    fun acceptsOnlyTheUidReturnedByFirebaseForTheCurrentSession() {
        assertTrue(AuthUidVerifier.matches("uid-123", "uid-123"))
        assertFalse(AuthUidVerifier.matches("uid-123", "uid-456"))
        assertFalse(AuthUidVerifier.matches("uid-123", null))
        assertFalse(AuthUidVerifier.matches(null, "uid-123"))
        assertFalse(AuthUidVerifier.matches("", ""))
    }
}
