package com.example

import com.example.firebase.ActivationCodeRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ActivationCodeRulesTest {

    @Test
    fun normalizeAndValidateCodeFormats() {
        assertEquals("TRK-ABCD-1234", ActivationCodeRules.normalizeCode(" trk-abcd-1234! "))
        assertEquals("TRK-ABCD1234", ActivationCodeRules.normalizeCode(" trk-abcd 1234! "))
        assertTrue(ActivationCodeRules.isValidCodeFormat("TRK-ABCD-1234"))
        assertFalse(ActivationCodeRules.isValidCodeFormat("ab"))
        assertFalse(ActivationCodeRules.isValidCodeFormat("$$$%%%"))

        val generated = ActivationCodeRules.generateCode("TRK")
        assertTrue(generated.startsWith("TRK-"))
        assertTrue(ActivationCodeRules.isValidCodeFormat(generated))
    }

    @Test
    fun expiryComputationAndChecks() {
        val now = 1_700_000_000_000L
        val computed = ActivationCodeRules.computeExpiresAtMs(0L, 30, now)
        assertEquals(now + 30L * 86_400_000L, computed)
        assertFalse(ActivationCodeRules.isExpired(computed, now + 10_000L))
        assertTrue(ActivationCodeRules.isExpired(computed, computed + 1L))
        assertEquals(30, ActivationCodeRules.remainingDays(computed, now))
        assertEquals(0, ActivationCodeRules.remainingDays(computed, computed + 5000L))

        // Existing expiry must never be overwritten/extended by client computation
        val fixed = now + 7L * 86_400_000L
        assertEquals(fixed, ActivationCodeRules.computeExpiresAtMs(fixed, 365, now))
    }
}
