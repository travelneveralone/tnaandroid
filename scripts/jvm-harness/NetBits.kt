package com.travelneveralone.tna
import java.time.Instant
// Copy of Net.kt parseInstant (Net.kt itself needs okhttp/serialization).
fun parseInstant(raw: String?): Instant? {
    if (raw.isNullOrBlank()) return null
    return runCatching { Instant.parse(raw) }.getOrNull()
        ?: runCatching { Instant.parse(raw.replace(" ", "T").let { if (it.endsWith("Z") || it.contains("+")) it else it + "Z" }) }.getOrNull()
}
