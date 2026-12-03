package com.travelneveralone.tna

/// The one-time code for signing in and for attaching a login number
/// (iOS `LoginCode`). It is 4 digits: the gateway (ProstoSMS) delivers a 3-4
/// digit code as a flash call - a call from a number whose last digits are the
/// code, about 1.5 ₽ instead of ~10 ₽ for an SMS. Where an operator blocks such
/// calls the same code comes as an SMS, so the screen has to mention both.
/// GoTrue's own code is 6 digits (it can't be shorter): the person gets only its
/// middle 4, and [AuthClient.verify] confirms them through the login-code edge
/// function, which knows the rest (TNACloud 0210). Test OTP numbers have 0XXXX0
/// codes in GoTrue, typed as XXXX. Attach codes (login-phones) are 4 digits of our own.
object LoginCode {
    /// Digits in a code. The app signs in by itself once all are typed.
    const val LENGTH = 4

    /// The line above the code field right after a code was requested.
    fun sentText(phone: String): String = "Сейчас позвоним на ${PhoneNumber.pretty(phone)}"

    /// Under the code field: where the code is and what if no call comes.
    const val CALL_HINT = "Отвечать не нужно: код - последние 4 цифры номера, с которого звонят. Если звонка нет, тот же код можно получить в SMS"

    /// A flash call does not reach a number in roaming, and some operators drop
    /// it silently. This long after the call the screen offers the code as an
    /// SMS, once per code (TNACloud 0212; the server refuses earlier asks).
    const val SMS_FALLBACK_AFTER_SECONDS = 20L

    /// The button that asks for the code as an SMS.
    const val SMS_BUTTON = "Звонка нет? Прислать код в SMS"

    /// After the SMS went out.
    const val SMS_SENT = "Отправили код в SMS. Он придёт в течение минуты"

    /// The field's placeholder.
    const val PLACEHOLDER = "Код из 4 цифр"
}
