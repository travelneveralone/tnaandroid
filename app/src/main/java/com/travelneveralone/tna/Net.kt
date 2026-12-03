package com.travelneveralone.tna

import android.content.Context
import android.net.ConnectivityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.TimeUnit

class NetworkMonitor(context: Context) {
    private val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
    var isOnline: Boolean by mutableStateOf(true)
        private set
    var isConstrained: Boolean by mutableStateOf(false)
        private set

    init {
        refresh()
        val request = NetworkRequest.Builder().addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET).build()
        cm.registerNetworkCallback(request, object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refresh()
            override fun onLost(network: Network) = refresh()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = refresh()
        })
    }

    fun refresh() {
        if (AppConfig.forceOffline) {
            isOnline = false
            isConstrained = true
            return
        }
        val network = cm.activeNetwork
        val caps = network?.let { cm.getNetworkCapabilities(it) }
        isOnline = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        isConstrained = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
    }
}

object AppConfig {
    const val useMock = false
    const val forceOffline = false
}

private val JSON = Json {
    ignoreUnknownKeys = true
    isLenient = true
    explicitNulls = false
}

class DiskCache(dir: File) {
    private val root = File(dir, "postgrest").apply { mkdirs() }

    fun read(key: String, maxAgeSec: Int?): String? {
        val file = file(key)
        if (!file.exists()) return null
        if (maxAgeSec != null) {
            val age = (System.currentTimeMillis() - file.lastModified()) / 1000
            if (age > maxAgeSec) return null
        }
        return runCatching { file.readText() }.getOrNull()
    }

    fun readStale(key: String): String? = file(key).takeIf { it.exists() }?.let { runCatching { it.readText() }.getOrNull() }

    fun write(key: String, body: String) {
        runCatching { file(key).writeText(body) }
    }

    /// Sign-out: nothing the previous person saw stays on the device.
    fun clear() {
        root.listFiles()?.forEach { runCatching { it.delete() } }
    }

    private fun file(key: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(key.toByteArray())
            .joinToString("") { "%02x".format(it) }
        return File(root, hash)
    }
}

/// Cached answers belong to one account: on a shared phone (testers switch
/// accounts all day) another person's role, trips or chats must never come
/// back from the cache (TNA-75, TNA-81, TNA-87). iOS drops its caches on a
/// sign-in into another account (`discardUserCaches`).
fun postgrestCacheKey(method: String, url: String, body: String?, user: String?): String =
    "${user ?: "-"} $method $url ${body.orEmpty()}"

/// Which answers may be cached at all: reads, and RPCs the caller marked as
/// read-only by passing a TTL. A write RPC must never answer from the cache -
/// a failed `join_waitlist` would otherwise "succeed" with an old reply.
fun postgrestCaches(method: String, path: String, ttlSec: Int?): Boolean =
    method == "GET" || (path.contains("/rpc/") && ttlSec != null)

class Postgrest(
    private val baseUrl: String,
    private val anonKey: String,
    private val token: suspend () -> String?,
    private val cache: DiskCache,
    private val online: () -> Boolean,
    /// Current account id: scopes the cache (see [postgrestCacheKey]).
    private val user: () -> String? = { null },
) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(40, TimeUnit.SECONDS)
        .callTimeout(60, TimeUnit.SECONDS)
        .build()
    private val jsonMedia = "application/json".toMediaType()

    /// Requests that outlive the caller's wait (see `cacheFallbackWaitMs`) finish here
    /// and refresh the cache for the next open.
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val isOffline: Boolean get() = !online()

    fun clearCache() = cache.clear()

    suspend fun get(table: String, query: List<Pair<String, String>>, ttlSec: Int?): String =
        call("GET", "rest/v1/$table", query, null, ttlSec)

    suspend fun post(table: String, body: String, prefer: String = "return=minimal"): String =
        call("POST", "rest/v1/$table", emptyList(), body, null, prefer)

    suspend fun patch(table: String, query: List<Pair<String, String>>, body: String) {
        call("PATCH", "rest/v1/$table", query, body, null, "return=minimal")
    }

    suspend fun delete(table: String, query: List<Pair<String, String>>) {
        call("DELETE", "rest/v1/$table", query, null, null, "return=minimal")
    }

    suspend fun rpc(name: String, body: String = "{}", ttlSec: Int? = null): String =
        call("POST", "rest/v1/rpc/$name", emptyList(), body, ttlSec)

    suspend fun function(name: String, body: String): String =
        call("POST", "functions/v1/$name", emptyList(), body, null)

    /// Edge function call that hands back the body whatever the status: some
    /// functions explain a refusal in it (login-phones). null = no answer at all.
    suspend fun functionBody(name: String, body: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val jwt = token()
            val request = Request.Builder()
                .url(baseUrl.trimEnd('/') + "/functions/v1/$name")
                .header("apikey", anonKey)
                .header("Authorization", "Bearer ${jwt ?: anonKey}")
                .header("Accept", "application/json")
                .post(body.toRequestBody(jsonMedia))
                .build()
            http.newCall(request).execute().use { response -> response.body?.string().orEmpty() }
        }.getOrNull()
    }

    /// Uploads carry whole files (a photo «как файл» is the 5-10 MB original):
    /// the API client's 60 s call limit cut them off on a mobile network and
    /// the send ended in «нет связи» (TNA-153).
    private val uploadHttp by lazy {
        http.newBuilder()
            .writeTimeout(2, TimeUnit.MINUTES)
            .readTimeout(2, TimeUnit.MINUTES)
            .callTimeout(5, TimeUnit.MINUTES)
            .build()
    }

    suspend fun upload(bucket: String, path: String, bytes: ByteArray, contentType: String): String =
        withContext(Dispatchers.IO) {
            val url = baseUrl.trimEnd('/') + "/storage/v1/object/$bucket/$path"
            val jwt = token()
            val request = Request.Builder()
                .url(url)
                .post(bytes.toRequestBody(contentType.toMediaType()))
                .header("apikey", anonKey)
                .header("Authorization", "Bearer ${jwt ?: anonKey}")
                .header("x-upsert", "true")
                .build()
            uploadHttp.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw TnaException("Сервер ответил ${response.code}. Файл не ушёл")
            }
            baseUrl.trimEnd('/') + "/storage/v1/object/public/$bucket/$path"
        }

    suspend fun signedUrls(bucket: String, paths: List<String>): Map<String, String> = withContext(Dispatchers.IO) {
        if (paths.isEmpty()) return@withContext emptyMap()
        val body = buildJsonObject {
            put("expiresIn", 60 * 60 * 24 * 30)
            put("paths", buildJsonArray { paths.forEach { add(JsonPrimitive(it)) } })
        }.toString()
        val url = baseUrl.trimEnd('/') + "/storage/v1/object/sign/$bucket"
        val jwt = token()
        val request = Request.Builder()
            .url(url)
            .post(body.toRequestBody(jsonMedia))
            .header("apikey", anonKey)
            .header("Authorization", "Bearer ${jwt ?: anonKey}")
            .build()
        http.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return@withContext emptyMap()
            val rows = JSON.parseToJsonElement(response.body?.string().orEmpty()).arrayOrEmpty()
            val out = mutableMapOf<String, String>()
            rows.forEach { el ->
                val row = el.jsonObjectOrNull() ?: return@forEach
                val signed = row.str("signedURL") ?: return@forEach
                val path = row.str("path") ?: return@forEach
                out[path] = baseUrl.trimEnd('/') + "/storage/v1" + signed
            }
            out
        }
    }

    private suspend fun call(
        method: String,
        path: String,
        query: List<Pair<String, String>>,
        body: String?,
        ttlSec: Int?,
        prefer: String? = null,
    ): String = withContext(Dispatchers.IO) {
        val url = buildString {
            append(baseUrl.trimEnd('/'))
            append('/')
            append(path)
            if (query.isNotEmpty()) {
                append('?')
                append(query.joinToString("&") { (k, v) ->
                    "${enc(k)}=${enc(v)}"
                })
            }
        }
        val cacheKey = postgrestCacheKey(method, url, body, user())
        val cached = postgrestCaches(method, path, ttlSec)
        if (cached) {
            if (!online()) {
                cache.readStale(cacheKey)?.let { return@withContext it }
                if (!online()) throw TnaException("Нет соединения с интернетом")
            }
            if (ttlSec != null) cache.read(cacheKey, ttlSec)?.let { return@withContext it }
            // Something is cached: wait for the server at most a few seconds, then show
            // the saved copy. The request is not cancelled, it still refreshes the cache.
            if (ttlSec != null) {
                cache.readStale(cacheKey)?.let { stale ->
                    val pending = background.async { send(method, url, cacheKey, cached, body, prefer) }
                    return@withContext withTimeoutOrNull(CACHE_FALLBACK_WAIT_MS) { pending.await() } ?: stale
                }
            }
        }
        send(method, url, cacheKey, cached, body, prefer)
    }

    private suspend fun send(
        method: String,
        url: String,
        cacheKey: String,
        cached: Boolean,
        body: String?,
        prefer: String?,
    ): String = withContext(Dispatchers.IO) {
        val jwt = token()
        val request = Request.Builder()
            .url(url)
            .header("apikey", anonKey)
            .header("Authorization", "Bearer ${jwt ?: anonKey}")
            .header("Accept", "application/json")
            .apply {
                // Which build is asking: lets the backend refuse a build it no
                // longer supports (426) instead of answering in a shape it can't read.
                AppBuild.headers.forEach { (k, v) -> header(k, v) }
                if (prefer != null) header("Prefer", prefer)
                if (body != null) method(method, body.toRequestBody(jsonMedia))
                else method(method, null)
            }
            .build()
        try {
            var (code, text) = execute(request)
            // Right after a token refresh, Supabase Auth can stamp `iat` a fraction
            // of a second ahead of PostgREST's clock: 401 PGRST303 "JWT issued at
            // future", while the same token works a second later. Nothing ran on
            // the server, so one re-send is safe for writes too (iOS PostgRESTClient.perform).
            if (tokenIssuedInFuture(code, text)) {
                delay(CLOCK_SKEW_RETRY_MS)
                val retried = execute(request)
                code = retried.first
                text = retried.second
            }
            // 426 = this build is no longer supported (0185): the update screen.
            if (code == 426) UpgradeSignal.fire()
            if (code !in 200..299) {
                if (cached) {
                    cache.readStale(cacheKey)?.let { return@withContext it }
                }
                throw TnaException("Сервер ответил $code. Запрос не прошёл - можно повторить", status = code)
            }
            if (cached) cache.write(cacheKey, text)
            text
        } catch (error: TnaException) {
            throw error
        } catch (error: Exception) {
            if (cached) {
                cache.readStale(cacheKey)?.let { return@withContext it }
            }
            throw TnaException(error.message ?: "Нет соединения с интернетом")
        }
    }

    private fun execute(request: Request): Pair<Int, String> =
        http.newCall(request).execute().use { response ->
            response.code to response.body?.string().orEmpty()
        }

    private fun enc(value: String): String = java.net.URLEncoder.encode(value, "UTF-8")

    private companion object {
        /// Same as iOS `PostgRESTClient.cacheFallbackWait`.
        const val CACHE_FALLBACK_WAIT_MS = 5_000L
        /// Same as iOS `PostgRESTClient.clockSkewRetryDelay`.
        const val CLOCK_SKEW_RETRY_MS = 1_500L
    }
}

/// [status] is the HTTP code when the server answered with an error, so a caller
/// can turn a known refusal (e.g. 403 on a booking) into plain words.
class TnaException(message: String, val status: Int? = null) : Exception(message)

/// 401 PGRST303 about the token's time claims (`iat`/`nbf`): a clock skew between
/// Auth and PostgREST, not a bad session. "JWT expired" is NOT matched - that one
/// needs a refresh, not a retry (iOS `PostgRESTClient.isTokenIssuedInFuture`).
fun tokenIssuedInFuture(status: Int, body: String): Boolean =
    status == 401 && body.contains("PGRST303") &&
        (body.contains("issued at future") || body.contains("not yet valid"))

const val TOO_MANY_CODE_ATTEMPTS = "Слишком много попыток. Попробуй чуть позже"

/// Why the server refused to text a login code (iOS `CodeRequestError`). The
/// send-sms hook answers with a ready Russian sentence; GoTrue's own limits
/// answer 429 in English and get a generic line. Null = nothing specific.
fun codeRequestMessage(status: Int, body: String): String? {
    val text = codeServerText(body)
    if (text != null && text.any { it in '\u0400'..'\u04FF' }) return text
    return if (status == 429) TOO_MANY_CODE_ATTEMPTS else null
}

/// GoTrue puts the reason in `msg`; older builds and hooks use other keys.
private fun codeServerText(body: String): String? {
    val obj = runCatching { JSON.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
    return listOf("msg", "message", "error_description").firstNotNullOfOrNull { obj.str(it)?.takeIf(String::isNotEmpty) }
        ?: obj["error"]?.jsonObjectOrNull()?.str("message")?.takeIf(String::isNotEmpty)
}

/// A refused code request: the words for the form and, when the server named
/// it, how long to wait - the countdown on the form ([CodeCooldown]).
class CodeRequestException(message: String, val retryAfterSec: Long?) : Exception(message)

/// The refusal as the form should show it, or null when the answer says
/// nothing specific (iOS `CodeRequestError.from`).
fun codeRequestError(status: Int, body: String): CodeRequestException? {
    val message = codeRequestMessage(status, body) ?: return null
    return CodeRequestException(message, codeServerText(body)?.let(::codeRequestWait))
}

/// How long a refusal asks to wait: "через 40 сек" / "через 5 мин" /
/// "через 3 ч" from the hook, "after 52 seconds" from GoTrue.
fun codeRequestWait(text: String): Long? {
    val patterns = listOf(
        Regex("""через\s+(\d+)\s*(сек|мин|ч)""", RegexOption.IGNORE_CASE) to mapOf("сек" to 1L, "мин" to 60L, "ч" to 3600L),
        Regex("""after\s+(\d+)\s*(second|minute|hour)""", RegexOption.IGNORE_CASE) to mapOf("second" to 1L, "minute" to 60L, "hour" to 3600L),
    )
    for ((regex, units) in patterns) {
        val match = regex.find(text) ?: continue
        val number = match.groupValues[1].toLongOrNull() ?: continue
        val unit = units[match.groupValues[2].lowercase()] ?: continue
        return number * unit
    }
    return null
}

/// The server did not accept a login code. [status] is GoTrue's answer.
class CodeVerifyException(val status: Int) : Exception("Сервер ответил $status. Запрос не прошёл - можно повторить")

/// Words for a code request that failed in any way.
fun codeRequestFailureText(error: Throwable): String = when (error) {
    is CodeRequestException -> error.message.orEmpty()
    is java.io.IOException -> "Нет связи. Проверь интернет и попробуй ещё раз"
    else -> "Не получилось отправить код. Попробуй ещё раз чуть позже"
}

/// Words for a code the server did not accept. GoTrue answers a wrong and an
/// expired code the same way, so one sentence covers both and points to the
/// way out (fix the digits or ask for a new code).
fun codeVerifyFailureText(error: Throwable): String = when {
    error is java.io.IOException -> "Нет связи. Проверь интернет и попробуй ещё раз"
    error is CodeVerifyException && error.status == 429 -> "Слишком много попыток. Подожди немного и попробуй снова"
    else -> "Код не подошёл или устарел. Проверь цифры или запроси новый"
}

/// Outcome of a biometric sign-in after a sign-out (iOS `QuickSignInResult`).
enum class QuickSignInResult {
    /// The kept session is live again.
    SignedIn,
    /// The server no longer accepts the kept session: an SMS code is needed.
    Expired,
    /// The server could not be reached; the kept session is still there.
    Offline,
    /// Nothing was kept on this device.
    Unavailable,
}

/// What refreshing the kept session means. [status] is null when the server
/// could not be reached. A 4xx is the server refusing the token itself;
/// 408 and 429 say nothing about the session.
fun quickSignInOutcome(status: Int?): QuickSignInResult = when {
    status == null -> QuickSignInResult.Offline
    status in 200..299 -> QuickSignInResult.SignedIn
    status in 400..499 && status != 408 && status != 429 -> QuickSignInResult.Expired
    else -> QuickSignInResult.Offline
}

/// The refresh token a sign-out left behind for a biometric sign-in (no SMS).
private const val QUICK_REFRESH = "quick_refresh"

class AuthSession(
    context: Context,
    private val baseUrl: String,
    private val anonKey: String,
) {
    private val prefs = context.getSharedPreferences("tna.auth", Context.MODE_PRIVATE)
    // Auth sits on the launch path: a slow 4G link must fail fast, not hang (iOS: 12 s / 20 s).
    private val http = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .callTimeout(20, TimeUnit.SECONDS)
        .build()
    private val mutex = Mutex()
    private val jsonMedia = "application/json".toMediaType()

    var accessToken: String? = prefs.getString("access", null)
        private set
    var refreshToken: String? = prefs.getString("refresh", null)
        private set
    var userId: String? = prefs.getString("user", null)
        private set
    private var expiresAtEpoch: Long = prefs.getLong("exp", 0L)

    suspend fun token(): String? = mutex.withLock {
        val now = System.currentTimeMillis() / 1000
        if (accessToken != null && expiresAtEpoch > now + 60) return accessToken
        if (refreshToken != null) {
            if (refresh()) return accessToken
            // 5xx / offline: keep a still-valid access token. A rejected refresh
            // already cleared the session, so the next step is a fresh anonymous user.
            if (accessToken != null && expiresAtEpoch > now) return accessToken
            if (accessToken == null) {
                signUpAnonymous()
                return accessToken
            }
            return null
        }
        signUpAnonymous()
        accessToken
    }

    /// `sub` does not change when the access token expires, so the id stays
    /// available offline without a refresh.
    suspend fun currentUserId(): UUID? {
        val raw = userId ?: accessToken?.let(::jwtSub)
        if (raw != null) return runCatching { UUID.fromString(raw) }.getOrNull()
        return token()?.let { userId?.let(UUID::fromString) }
    }

    suspend fun requestCode(phone: String) = withContext(Dispatchers.IO) {
        val jwt = token()
        val digits = PhoneNumber.digits(phone)
        // An account can have several numbers. If this one is a second number of
        // an existing account, the server makes it that account's primary first,
        // so the sign-in below lands there instead of creating a new account.
        // Best-effort: a failure here must not stop the code from going out.
        if (jwt != null) {
            runCatching {
                exchange("/functions/v1/login-phones", """{"action":"resolve","phone":"+$digits"}""", bearer = jwt)
            }
        }
        val body = """{"phone":"$digits"}"""
        val (code, text) = exchange("/auth/v1/otp", body, bearer = null)
        if (code !in 200..299) {
            throw codeRequestError(code, text) ?: TnaException("Сервер ответил $code. Запрос не прошёл - можно повторить")
        }
    }

    /// «Прислать код в SMS» (TNACloud 0212): the live code's 4 digits once more
    /// as a plain SMS - the flash call did not come. Once per code; a refusal
    /// is a [CodeRequestException] with the server's sentence (iOS AuthSession).
    suspend fun requestCodeBySms(phone: String) = withContext(Dispatchers.IO) {
        val digits = PhoneNumber.digits(phone)
        val (code, text) = exchange("/functions/v1/login-code", """{"action":"sms","phone":"$digits"}""", bearer = null)
        if (code !in 200..299) {
            throw codeRequestError(code, text) ?: TnaException("Сервер ответил $code. Запрос не прошёл - можно повторить")
        }
    }

    suspend fun verify(phone: String, code: String): ReturningCustomer? = withContext(Dispatchers.IO) {
        val digits = PhoneNumber.digits(phone)
        val body = """{"type":"sms","phone":"$digits","token":"$code"}"""
        // login-code, not GoTrue's /verify: the person types 4 digits (a flash
        // call), GoTrue's code is 6; the function finds the full code and
        // answers with GoTrue's own response (TNACloud 0210, iOS AuthSession).
        val (status, text) = exchange("/functions/v1/login-code", body, bearer = null)
        if (status !in 200..299) throw CodeVerifyException(status)
        store(text)
        // An SMS sign-in supersedes whatever an earlier sign-out kept.
        forgetQuickSignIn()
        null
    }

    suspend fun currentPhone(): String? = userField("phone")
    suspend fun currentNameHint(): String? = userField("phone")

    suspend fun sessionIsAnonymous(): Boolean? = withContext(Dispatchers.IO) {
        val jwt = token() ?: return@withContext null
        val (status, text) = exchange("/auth/v1/user", null, bearer = jwt, method = "GET")
        if (status !in 200..299) return@withContext null
        val obj = runCatching { JSON.parseToJsonElement(text).jsonObject }.getOrNull() ?: return@withContext null
        obj.bool("is_anonymous") ?: (obj.str("phone").isNullOrEmpty() && obj.str("email").isNullOrEmpty())
    }

    /// [keepForQuickSignIn]: the user has the biometric lock on. The session is
    /// then set aside instead of thrown away, so coming back takes a fingerprint
    /// and not a paid SMS. Nothing uses it until [quickSignIn].
    fun signOut(keepForQuickSignIn: Boolean = false) {
        val kept = if (keepForQuickSignIn) refreshToken else null
        accessToken = null
        refreshToken = null
        userId = null
        // An editor applies clear() first, whatever the call order.
        val edit = prefs.edit().clear()
        if (kept != null) edit.putString(QUICK_REFRESH, kept)
        edit.apply()
    }

    /// Whether a sign-out left a session behind for a biometric sign-in.
    val hasQuickSignIn: Boolean get() = prefs.contains(QUICK_REFRESH)

    /// Drops the kept session (another number signed in, account deleted).
    fun forgetQuickSignIn() {
        prefs.edit().remove(QUICK_REFRESH).apply()
    }

    /// Brings back the session kept by [signOut]. The caller has already
    /// checked biometrics. The kept refresh token is exchanged right away: a
    /// session the server dropped must surface here, as Expired, and not later
    /// as a silently anonymous user.
    suspend fun quickSignIn(): QuickSignInResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val kept = prefs.getString(QUICK_REFRESH, null) ?: return@withLock QuickSignInResult.Unavailable
            val reply = runCatching {
                exchange("/auth/v1/token?grant_type=refresh_token", """{"refresh_token":"$kept"}""", bearer = null)
            }.getOrNull()
            val outcome = quickSignInOutcome(reply?.first)
            when (outcome) {
                QuickSignInResult.SignedIn -> {
                    store(reply?.second.orEmpty())
                    forgetQuickSignIn()
                }
                QuickSignInResult.Expired -> forgetQuickSignIn()
                else -> Unit
            }
            outcome
        }
    }

    suspend fun deleteAccount() = withContext(Dispatchers.IO) {
        val jwt = token() ?: throw TnaException("Нет соединения с интернетом")
        val (status, _) = exchange("/functions/v1/delete-account", "{}", bearer = jwt, method = "POST")
        if (status !in 200..299) throw TnaException("Сервер ответил $status. Запрос не прошёл - можно повторить")
        signOut()
    }

    private suspend fun signUpAnonymous() {
        val (status, text) = exchange("/auth/v1/signup", "{}", bearer = null)
        if (status !in 200..299) return
        store(text)
    }

    private suspend fun refresh(): Boolean {
        val refresh = refreshToken ?: return false
        val (status, text) = exchange(
            "/auth/v1/token?grant_type=refresh_token",
            """{"refresh_token":"$refresh"}""",
            bearer = null,
        )
        if (status !in 200..299) {
            if (status in 400..499 && status != 408 && status != 429) {
                accessToken = null
                refreshToken = null
            }
            return false
        }
        store(text)
        return true
    }

    private fun store(text: String) {
        val obj = runCatching { JSON.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        accessToken = obj.str("access_token") ?: accessToken
        refreshToken = obj.str("refresh_token") ?: refreshToken
        val tokenNow = accessToken
        userId = obj["user"]?.jsonObjectOrNull()?.str("id")
            ?: obj.str("id")
            ?: tokenNow?.let(::jwtSub)
            ?: userId
        val seconds = obj.int("expires_in")
        expiresAtEpoch = when {
            seconds != null -> System.currentTimeMillis() / 1000 + seconds
            tokenNow != null -> jwtExp(tokenNow) ?: (System.currentTimeMillis() / 1000 + 3600)
            else -> expiresAtEpoch
        }
        prefs.edit()
            .putString("access", accessToken)
            .putString("refresh", refreshToken)
            .putString("user", userId)
            .putLong("exp", expiresAtEpoch)
            .apply()
    }

    private fun jwtPayload(token: String): JsonObject? {
        val parts = token.split('.')
        if (parts.size < 2) return null
        val body = parts[1].replace('-', '+').replace('_', '/')
        val padded = body + "=".repeat((4 - body.length % 4) % 4)
        val json = runCatching { String(java.util.Base64.getDecoder().decode(padded)) }.getOrNull() ?: return null
        return runCatching { JSON.parseToJsonElement(json).jsonObject }.getOrNull()
    }

    private fun jwtSub(token: String): String? = jwtPayload(token)?.str("sub")

    private fun jwtExp(token: String): Long? = jwtPayload(token)?.int("exp")?.toLong()

    private suspend fun userField(name: String): String? = withContext(Dispatchers.IO) {
        val jwt = token() ?: return@withContext null
        val (status, text) = exchange("/auth/v1/user", null, bearer = jwt, method = "GET")
        if (status !in 200..299) return@withContext null
        runCatching { JSON.parseToJsonElement(text).jsonObject.str(name) }.getOrNull()
    }

    private fun post(path: String, body: String, bearer: String?): Int =
        exchange(path, body, bearer).first

    private fun exchange(path: String, body: String?, bearer: String?, method: String = "POST"): Pair<Int, String> {
        val request = Request.Builder()
            .url(baseUrl.trimEnd('/') + path)
            .header("apikey", anonKey)
            .header("Content-Type", "application/json")
            .apply { if (bearer != null) header("Authorization", "Bearer $bearer") }
            .method(method, body?.toRequestBody(jsonMedia))
            .build()
        http.newCall(request).execute().use { response ->
            return response.code to (response.body?.string().orEmpty())
        }
    }
}

/// Persisted account facts, mirrored into Compose state so every screen redraws on
/// login / logout / rename (plain SharedPreferences getters never trigger recomposition).
class AccountStore(context: Context) {
    private val prefs = context.getSharedPreferences("tna.account", Context.MODE_PRIVATE)
    private var nameState by mutableStateOf(prefs.getString("name", "").orEmpty())
    private var phoneState by mutableStateOf(prefs.getString("phone", "").orEmpty())
    private var registeredState by mutableStateOf(prefs.getBoolean("registered", false))
    private var avatarState by mutableStateOf(prefs.getString("avatar", null))

    var name: String
        get() = nameState
        set(value) { nameState = value; prefs.edit().putString("name", value).apply() }
    var phone: String
        get() = phoneState
        set(value) { phoneState = value; prefs.edit().putString("phone", value).apply() }
    var isRegistered: Boolean
        get() = registeredState
        set(value) { registeredState = value; prefs.edit().putBoolean("registered", value).apply() }
    var avatarPath: String?
        get() = avatarState
        set(value) { avatarState = value; prefs.edit().putString("avatar", value).apply() }
    /// Phone of the account a sign-out kept for a biometric sign-in; shown on
    /// the login sheet. Empty when nothing is kept.
    private var quickPhoneState by mutableStateOf(prefs.getString("quick_phone", "").orEmpty())
    var quickPhone: String
        get() = quickPhoneState
        set(value) { quickPhoneState = value; prefs.edit().putString("quick_phone", value).apply() }
}

fun JsonObject.str(key: String): String? = this[key]?.jsonPrimitive?.contentOrNull
fun JsonObject.int(key: String): Int? = this[key]?.jsonPrimitive?.intOrNull
    ?: this[key]?.jsonPrimitive?.contentOrNull?.toIntOrNull()
fun JsonObject.bool(key: String): Boolean? = this[key]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull()
fun JsonObject.dbl(key: String): Double? = this[key]?.jsonPrimitive?.doubleOrNull
fun JsonElement.jsonPrimitiveOrNull(): String? = (this as? JsonPrimitive)?.contentOrNull
fun JsonElement.jsonObjectOrNull(): JsonObject? = this as? JsonObject
fun JsonElement.arrayOrEmpty(): JsonArray = this as? JsonArray ?: JsonArray(emptyList())

fun parseInstant(raw: String?): Instant? {
    if (raw.isNullOrBlank()) return null
    return runCatching { Instant.parse(raw) }.getOrNull()
        ?: runCatching { Instant.parse(raw.replace(" ", "T").let { if (it.endsWith("Z") || it.contains("+")) it else it + "Z" }) }.getOrNull()
}

/** «3 нояб. 2026 г.» - the feed date, like iOS SupabaseDate.displayDate. */
fun displayDay(raw: String?): String {
    val instant = parseInstant(raw) ?: return ""
    return DateTimeFormatter.ofPattern("d MMM yyyy 'г.'", java.util.Locale("ru"))
        .withZone(java.time.ZoneId.systemDefault())
        .format(instant)
}

fun displayTime(raw: String?): String {
    val instant = parseInstant(raw) ?: return ""
    return DateTimeFormatter.ofPattern("HH:mm")
        .withZone(java.time.ZoneId.systemDefault())
        .format(instant)
}

object Mappers {
    fun tour(obj: JsonObject): Tour {
        val imageRows = obj["tour_images"]?.arrayOrEmpty()?.mapNotNull { it.jsonObjectOrNull() }
            ?.sortedBy { it.int("sort") ?: 0 }.orEmpty()
        val images = imageRows.mapNotNull { it.str("url") }
        // Payloads cached before 0169 have no focus: centre.
        val photoFocus = imageRows.mapNotNull { row ->
            row.str("url")?.let { it to ImageFocus.of(row.dbl("focus_x"), row.dbl("focus_y")) }
        }.toMap()
        val cover = obj.str("image_url")
        val days = obj["tour_days"]?.arrayOrEmpty()?.mapNotNull { el ->
            val day = el.jsonObjectOrNull() ?: return@mapNotNull null
            DayPlan(day = day.int("day_number") ?: 0, title = day.str("title").orEmpty(), details = day.str("details").orEmpty())
        }?.sortedBy { it.day }.orEmpty()
        val departures = obj["departures"]?.arrayOrEmpty()?.mapNotNull { el ->
            val row = el.jsonObjectOrNull() ?: return@mapNotNull null
            Departure(
                // «Сакура · 28 мар – 7 апр 2027» - always with the year (TNA-67).
                label = DepartureDates.tagged(
                    DepartureDates.label(
                        Dates.parseDay(row.str("starts_on")), Dates.parseDay(row.str("ends_on")), row.str("label").orEmpty(),
                    ),
                    row.str("tag"),
                ),
                spotsLeft = row.int("spots_left") ?: 0,
                startsOn = Dates.parseDay(row.str("starts_on")),
                backendId = row.str("id")?.let(UUID::fromString),
            )
        }?.filter { it.isUpcoming }?.sortedBy { it.startsOn ?: LocalDate.MAX }.orEmpty()
        val id = UUID.fromString(obj.str("id"))
        return Tour(
            name = obj.str("name").orEmpty(),
            tagline = obj.str("tagline").orEmpty(),
            hashtag = obj.str("hashtag").orEmpty(),
            region = TourRegion.fromRaw(obj.str("region").orEmpty()),
            days = obj.int("days") ?: 0,
            km = obj.int("km") ?: 0,
            priceFrom = obj.int("price_from") ?: 0,
            difficulty = obj.int("difficulty") ?: 1,
            maxAltitude = obj.int("max_altitude") ?: 0,
            symbol = obj.str("symbol").orEmpty(),
            colors = listOf(hex(obj.str("color_start")), hex(obj.str("color_end"))),
            departures = departures,
            program = days,
            includes = obj["includes"]?.arrayOrEmpty()?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
            backendId = id,
            imageUrl = cover ?: images.firstOrNull(),
            images = images,
            imageFocus = if (cover != null) ImageFocus.of(obj.dbl("image_focus_x"), obj.dbl("image_focus_y"))
                else images.firstOrNull()?.let { photoFocus[it] } ?: ImageFocus.Center,
            photoFocus = photoFocus,
            videoUrl = obj.str("video_url")?.takeIf { it.isNotEmpty() },
            // Absent before 0173 and in older cached payloads.
            packingList = obj["packing_list"]?.arrayOrEmpty()?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty(),
        )
    }

    fun hex(raw: String?): Long {
        val cleaned = raw?.trim()?.removePrefix("#").orEmpty()
        return cleaned.toLongOrNull(16) ?: Palette.accent
    }
}
