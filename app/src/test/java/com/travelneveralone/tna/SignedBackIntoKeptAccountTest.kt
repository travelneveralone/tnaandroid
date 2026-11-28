package com.travelneveralone.tna

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/// Mirrors TNATests/Auth/SignedBackIntoKeptAccountTests.swift (TNA-132).
class SignedBackIntoKeptAccountTest {
    @Test fun sameNumberBySmsKeepsTheLock() {
        assertTrue(AppLock.signedBackIntoKeptAccount("+7 999 000-00-00", "8 999 000 00 00"))
    }

    @Test fun otherNumberStartsWithoutTheLock() {
        assertFalse(AppLock.signedBackIntoKeptAccount("+7 999 000-00-00", "+79990000001"))
    }

    @Test fun nothingKeptNothingRestored() {
        assertFalse(AppLock.signedBackIntoKeptAccount("", "+79990000000"))
    }
}
