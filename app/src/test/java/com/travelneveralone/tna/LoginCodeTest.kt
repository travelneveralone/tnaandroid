package com.travelneveralone.tna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/// Mirrors TNATests/Auth/LoginCodeTests.swift.
class LoginCodeTest {
    /// A flash call carries only 3-4 digits, and the server is set to 4
    /// (GOTRUE_SMS_OTP_LENGTH, login-phones CODE_LENGTH).
    @Test fun codeIsFourDigits() {
        assertEquals(4, LoginCode.LENGTH)
        assertEquals(LoginCode.LENGTH, LoginPhonesFlow.CODE_LENGTH)
    }

    @Test fun textsTellAboutTheCallAndTheSmsFallback() {
        assertTrue(LoginCode.sentText("+79161234567").contains("позвоним"))
        assertTrue(LoginCode.CALL_HINT.contains("${LoginCode.LENGTH} цифры"))
        assertTrue(LoginCode.CALL_HINT.contains("SMS"))
        assertTrue(LoginCode.PLACEHOLDER.contains("${LoginCode.LENGTH}"))
        for (text in listOf(LoginCode.sentText("+79161234567"), LoginCode.CALL_HINT, LoginCode.PLACEHOLDER)) {
            assertFalse(text.contains("—"))
        }
    }
}
