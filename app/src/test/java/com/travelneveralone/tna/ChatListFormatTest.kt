package com.travelneveralone.tna

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

// Mirrors TNAiOS TNATests/Chats/ChatListFormatTests.swift.
class ChatListFormatTest {

    private val zone = ZoneId.of("Europe/Amsterdam")
    /** Wednesday 2026-11-25 15:00 Amsterdam. */
    private val now = LocalDateTime.of(2026, 11, 25, 15, 0).atZone(zone).toInstant()

    private fun at(y: Int, m: Int, d: Int, h: Int = 10, min: Int = 5): Instant =
        LocalDateTime.of(y, m, d, h, min).atZone(zone).toInstant()

    private fun thread(
        title: String, kind: ChatThreadKind, minutesAgo: Long, unread: Int = 0,
        muted: Boolean = false, archived: Boolean = false, support: Boolean = false,
    ) = ChatThread(
        title = title, subtitle = "", lastMessage = "", time = "", unread = unread, icon = "",
        colors = emptyList(), isPinned = support, kind = kind,
        lastActivity = Instant.now().minusSeconds(minutesAgo * 60),
        isSupport = support, muted = muted, archived = archived,
    )

    private val threads = listOf(
        thread("Поддержка", ChatThreadKind.Support, 90, unread = 1, support = true),
        thread("Лансароте", ChatThreadKind.Trip, 30, unread = 1, muted = true),
        thread("Камчатка", ChatThreadKind.Trip, 5, unread = 1),
        thread("Пётр", ChatThreadKind.Direct, 2),
        thread("Байкал", ChatThreadKind.Trip, 1, unread = 1, archived = true),
    )

    @Test fun allKeepsSupportOnTopThenNewestFirst() {
        assertEquals(listOf("Поддержка", "Пётр", "Камчатка", "Лансароте"),
            ChatListFormat.threadsIn(ChatFilter.All, threads).map { it.title })
    }

    @Test fun foldersHoldTheirKindOnly() {
        assertEquals(listOf("Камчатка", "Лансароте"), ChatListFormat.threadsIn(ChatFilter.Trips, threads).map { it.title })
        assertEquals(listOf("Пётр"), ChatListFormat.threadsIn(ChatFilter.Direct, threads).map { it.title })
        assertEquals(listOf("Поддержка"), ChatListFormat.threadsIn(ChatFilter.Support, threads).map { it.title })
    }

    @Test fun supportFolderShowsPlaceholderBeforeLoad() {
        assertTrue(ChatListFormat.threadsIn(ChatFilter.Support, emptyList()).single().isSupport)
        assertTrue(ChatListFormat.threadsIn(ChatFilter.Trips, emptyList()).isEmpty())
    }

    @Test fun unreadCountSkipsMutedAndArchived() {
        assertEquals(2, ChatListFormat.unreadCount(ChatFilter.All, threads))
        assertEquals(1, ChatListFormat.unreadCount(ChatFilter.Trips, threads))
        assertEquals(0, ChatListFormat.unreadCount(ChatFilter.Direct, threads))
        assertEquals(1, ChatListFormat.unreadCount(ChatFilter.Support, threads))
    }

    @Test fun todayShowsClock() = assertEquals("09:07", ChatListFormat.time(at(2026, 11, 25, 9, 7), now = now, zone = zone))
    @Test fun yesterdayIsAWord() = assertEquals("вчера", ChatListFormat.time(at(2026, 11, 24, 23, 59), now = now, zone = zone))
    @Test fun lastWeekShowsWeekday() = assertEquals("вс", ChatListFormat.time(at(2026, 11, 22), now = now, zone = zone))

    @Test fun olderShowsDate() {
        assertEquals("18.11", ChatListFormat.time(at(2026, 11, 18), now = now, zone = zone))
        assertEquals("02.03.25", ChatListFormat.time(at(2025, 3, 2), now = now, zone = zone))
    }

    @Test fun noDateFallsBack() = assertEquals("14:02", ChatListFormat.time(null, "14:02", now, zone))

    @Test fun tripTitleSplits() {
        assertEquals("Байкал НГ 2027" to "31 дек 2026 – 5 янв",
            ChatListFormat.splitTitle("Байкал НГ 2027 · 31 дек 2026 – 5 янв", ChatThreadKind.Trip))
    }

    @Test fun otherTitlesStayWhole() {
        assertNull(ChatListFormat.splitTitle("Аня · TNA", ChatThreadKind.Direct).second)
        assertEquals("Сообщество", ChatListFormat.splitTitle("Сообщество", ChatThreadKind.Trip).first)
    }
}
