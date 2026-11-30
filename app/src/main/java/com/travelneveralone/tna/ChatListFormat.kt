package com.travelneveralone.tna

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

// Pure rules of the chats list. Port of TNAiOS Features/Chats/ChatListFormat.swift.

/** Folders above the chats list (Telegram-style tabs). */
enum class ChatFilter(val title: String, val emptyText: String) {
    All("Все", "Здесь пока пусто"),
    Trips("Заезды", "Чаты заездов появятся, когда ты поедешь в тур"),
    Direct("Личные", "Личных переписок пока нет"),
    Support("Поддержка", "Здесь пока пусто");

    fun contains(t: ChatThread): Boolean = when (this) {
        All -> true
        Trips -> !t.isSupport && (t.kind == ChatThreadKind.Trip || t.kind == ChatThreadKind.Community)
        Direct -> !t.isSupport && t.kind == ChatThreadKind.Direct
        Support -> t.isSupport
    }
}

object ChatListFormat {

    /**
     * Chats of a folder. «Все» keeps support pinned on top, then everything else
     * newest first; the other folders are newest first. Archived chats live in
     * the archive sheet, not here.
     */
    fun threadsIn(filter: ChatFilter, all: List<ChatThread>): List<ChatThread> {
        val visible = all.filter { !it.archived && it.belongsInChatList }
        val support = visible.firstOrNull { it.isSupport } ?: ChatThread.supportPlaceholder
        val rest = visible.filter { !it.isSupport && filter.contains(it) }.sortedByDescending { it.lastActivity }
        return when (filter) {
            ChatFilter.All -> listOf(support) + rest
            ChatFilter.Support -> listOf(support)
            ChatFilter.Trips, ChatFilter.Direct -> rest
        }
    }

    /** Chats with something new in a folder - the number on its tab. Muted chats don't count. */
    fun unreadCount(filter: ChatFilter, all: List<ChatThread>): Int =
        threadsIn(filter, all).count { it.unread > 0 && !it.muted }

    private val ru = Locale.forLanguageTag("ru")

    /**
     * Date of the last message, Telegram-style: «14:02» today, «вчера», a weekday
     * («ср») within the last week, «23.11» this year, «23.11.25» older.
     * No date → [fallback] (the server's preformatted time).
     */
    fun time(at: Instant?, fallback: String = "", now: Instant = Instant.now(), zone: ZoneId = ZoneId.systemDefault()): String {
        if (at == null) return fallback
        val then = at.atZone(zone)
        val today: LocalDate = now.atZone(zone).toLocalDate()
        val days = ChronoUnit.DAYS.between(then.toLocalDate(), today)
        return when {
            days == 0L -> then.format(DateTimeFormatter.ofPattern("HH:mm"))
            days == 1L -> "вчера"
            days in 2..6 -> then.dayOfWeek.getDisplayName(TextStyle.SHORT, ru).lowercase(ru).take(2)
            then.year == today.year -> then.format(DateTimeFormatter.ofPattern("dd.MM"))
            else -> then.format(DateTimeFormatter.ofPattern("dd.MM.yy"))
        }
    }

    /**
     * A trip chat is titled «Tour · departure» on the server. The list shows the
     * tour as the title and the departure as its own line. Other chats keep the title whole.
     */
    fun splitTitle(title: String, kind: ChatThreadKind): Pair<String, String?> {
        if (kind != ChatThreadKind.Trip) return title to null
        val i = title.indexOf(" · ")
        if (i < 0) return title to null
        val name = title.substring(0, i).trim()
        val detail = title.substring(i + 3).trim()
        if (name.isEmpty()) return title to null
        return name to detail.ifEmpty { null }
    }
}
