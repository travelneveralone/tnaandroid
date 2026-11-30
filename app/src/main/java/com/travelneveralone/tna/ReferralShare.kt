package com.travelneveralone.tna

import java.net.URLEncoder

/**
 * The text a client sends a friend from «Поделиться» in the referral block.
 * A bare "join TNA" left the friend with no idea where to get the app, so the
 * message carries both store links and says where the code goes.
 * Mirrors iOS ReferralShare.swift - keep the wording identical.
 */
object ReferralShare {
    const val APP_STORE_URL = "https://apps.apple.com/app/id6821933616"

    /** Prod package id. `referrer` survives the Play install (Install Referrer API),
     *  so the app can later pick the code up without the friend typing it. */
    fun playStoreUrl(code: String): String =
        "https://play.google.com/store/apps/details?id=com.travelneveralone.android&referrer=" +
            URLEncoder.encode("ref=$code", "UTF-8")

    fun message(code: String): String = """
        |Присоединяйся к TNA - авторским путешествиям в компании. По моему коду $code - 6 000 ₽ на первую поездку.
        |
        |1. Скачай приложение:
        |iPhone: $APP_STORE_URL
        |Android: ${playStoreUrl(code)}
        |2. Войди по номеру телефона.
        |3. Профиль → «Ввести код друга» → $code
    """.trimMargin()
}
