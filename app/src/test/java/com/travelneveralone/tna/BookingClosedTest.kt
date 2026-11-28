package com.travelneveralone.tna

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test

/// Mirrors TNATests/Services/BookingClosedErrorTests.swift: a blacklisted
/// client's booking is refused with 403 and must read in plain words.
class BookingClosedTest {
    @Test fun forbiddenBecomesPlainMessage() = runBlocking {
        try {
            bookingClosedMapping<Unit> { throw TnaException("Сервер ответил 403", status = 403) }
            fail("expected an error")
        } catch (error: TnaException) {
            assertEquals(BOOKING_CLOSED_MESSAGE, error.message)
        }
    }

    @Test fun otherFailuresPassThrough() = runBlocking {
        try {
            bookingClosedMapping<Unit> { throw TnaException("Сервер ответил 500", status = 500) }
            fail("expected an error")
        } catch (error: TnaException) {
            assertEquals(500, error.status)
        }
    }

    @Test fun successIsReturned() = runBlocking {
        assertEquals(7, bookingClosedMapping { 7 })
    }
}
