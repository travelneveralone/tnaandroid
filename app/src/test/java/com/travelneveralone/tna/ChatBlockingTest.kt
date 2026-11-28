package com.travelneveralone.tna

import java.util.UUID
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/// Mirrors TNATests/Chats/ChatBlockTests.swift (TNA-126).
class ChatBlockingTest {
    private fun thread(kind: ChatThreadKind, peer: UUID? = null) = ChatThread(
        title = "T", subtitle = "", lastMessage = "", time = "", unread = 0, icon = "",
        colors = emptyList(), isPinned = false, kind = kind, otherUserId = peer,
    )

    @Test fun blockIsOfferedOnlyInDirectChats() {
        assertTrue(ChatBlocking.canBlockAuthors(thread(ChatThreadKind.Direct)))
        assertFalse(ChatBlocking.canBlockAuthors(thread(ChatThreadKind.Trip)))
        assertFalse(ChatBlocking.canBlockAuthors(thread(ChatThreadKind.Support)))
    }

    @Test fun blockedPeerShowsTheUnblockBar() {
        val peer = UUID.randomUUID()
        assertTrue(ChatBlocking.isPeerBlocked(thread(ChatThreadKind.Direct, peer), setOf(peer)))
        assertFalse(ChatBlocking.isPeerBlocked(thread(ChatThreadKind.Direct, peer), emptySet()))
        assertFalse(ChatBlocking.isPeerBlocked(thread(ChatThreadKind.Trip, peer), setOf(peer)))
    }
}
