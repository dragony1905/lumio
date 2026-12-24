package com.dragony.lumio.core.account

import android.content.Context
import android.content.SharedPreferences
import android.os.Handler
import android.os.Looper
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * The shared Lumio / ORBİT account. Signs in to the same backend (and the same accounts) as the
 * ORBİT game: username + password, or Google. The session is kept in SharedPreferences
 * "lumio_account"; [sessionJson] gives it back in ORBİT's own localStorage format.
 *
 * All network work runs on one background thread, so calls never overlap; every callback is
 * posted to the main thread.
 */
object LumioAccount {

    /* ---------------- Backend config (same values as ORBİT's client) ---------------- */

    const val BASE_URL = "https://c--11fd4de8-1fa4-417e-b2d7-5336fc077063-prod.lovable.cloud"
    const val PUBLISHABLE_KEY = "sb_publishable_oo_Uzh2bOefa8TSlAmhoYA_5UTusp2O"
    const val GOOGLE_WEB_CLIENT_ID = "110438210135-1gskhlarq8nu7hpvg8smpc6c0qd5ccd5.apps.googleusercontent.com"

    /** Usernames are mapped to this e-mail domain for the password sign-in. */
    const val EMAIL_DOMAIN = "oyuncu.orbit.invalid"

    /** The localStorage key ORBİT keeps its session under; the value is [sessionJson]. */
    const val ORBIT_SESSION_KEY = "orbit.__sess"

    const val USERNAME_MIN = 3
    const val USERNAME_MAX = 16
    const val PASSWORD_MIN = 6
    const val PASSWORD_MAX = 72

    private val USERNAME_REGEX = Regex("^[a-z0-9_][a-z0-9_.]{1,14}[a-z0-9_]$")

    /** Refresh the access token when it expires within this many seconds. */
    private const val REFRESH_MARGIN_S = 90L
    private const val TIMEOUT_MS = 15_000
    private const val LOGOUT_TIMEOUT_MS = 6_000

    /* ---------------- Public types ---------------- */

    enum class ErrorKind {
        BAD_USERNAME,
        BAD_PASSWORD,
        USERNAME_TAKEN,
        RATE_LIMITED,
        TOO_MANY_REQUESTS,
        INVALID_CREDENTIALS,
        NETWORK,
        /** The session is gone (refresh token refused, or not signed in). */
        SIGNED_OUT,
        UNKNOWN,
    }

    class AccountException(val kind: ErrorKind, message: String? = null) : Exception(message ?: kind.name)

    /** What the account screen shows. [username] may be empty for a fresh Google account. */
    data class Profile(val userId: String, val username: String, val google: Boolean)

    /** Called on the main thread whenever the user signs in or out. */
    fun interface Listener {
        fun onAccountChanged(signedIn: Boolean)
    }

    /* ---------------- State ---------------- */

    private const val PREFS = "lumio_account"
    private const val K_ACCESS = "access_token"
    private const val K_REFRESH = "refresh_token"
    private const val K_EXPIRES = "expires_at"
    private const val K_USER_ID = "user_id"
    private const val K_USERNAME = "username"
    private const val K_GOOGLE = "google"

    private val executor: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "lumio-account").apply { isDaemon = true }
    }
    private val main = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArrayList<Listener>()

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isSignedIn(ctx: Context): Boolean {
        val p = prefs(ctx)
        return !p.getString(K_REFRESH, null).isNullOrEmpty() && !p.getString(K_USER_ID, null).isNullOrEmpty()
    }

    /** The signed-in username, or null when signed out. */
    fun username(ctx: Context): String? =
        if (isSignedIn(ctx)) prefs(ctx).getString(K_USERNAME, "") ?: "" else null

    fun isGoogleLinked(ctx: Context): Boolean = isSignedIn(ctx) && prefs(ctx).getBoolean(K_GOOGLE, false)

    fun userId(ctx: Context): String? = if (isSignedIn(ctx)) prefs(ctx).getString(K_USER_ID, null) else null

    /** The cached profile, or null when signed out. No network. */
    fun profile(ctx: Context): Profile? {
        if (!isSignedIn(ctx)) return null
        val p = prefs(ctx)
        return Profile(
            userId = p.getString(K_USER_ID, "") ?: "",
            username = p.getString(K_USERNAME, "") ?: "",
            google = p.getBoolean(K_GOOGLE, false),
        )
    }

    /**
     * The session in ORBİT's localStorage format (key [ORBIT_SESSION_KEY]):
     * {"access_token","refresh_token","expires_at","user":{"id"}}. Null when signed out.
     */
    fun sessionJson(ctx: Context): String? {
        if (!isSignedIn(ctx)) return null
        val p = prefs(ctx)
        return JSONObject().apply {
            put("access_token", p.getString(K_ACCESS, "") ?: "")
            put("refresh_token", p.getString(K_REFRESH, "") ?: "")
            put("expires_at", p.getLong(K_EXPIRES, 0L))
            put("user", JSONObject().put("id", p.getString(K_USER_ID, "") ?: ""))
        }.toString()
    }

    fun addListener(l: Listener) {
        listeners.addIfAbsent(l)
    }

    fun removeListener(l: Listener) {
        listeners.remove(l)
    }

    /** Trim + lowercase, as ORBİT does. */
    fun normalizeUsername(raw: String): String = raw.trim().lowercase(java.util.Locale.ROOT)

    fun isValidUsername(username: String): Boolean =
        USERNAME_REGEX.matches(username) && !username.contains("..")

    fun isValidPassword(password: String): Boolean = password.length in PASSWORD_MIN..PASSWORD_MAX

    /* ---------------- Public calls (async, callbacks on the main thread) ---------------- */

    /** Creates an ORBİT account, then signs in to it. */
    fun register(ctx: Context, username: String, password: String, callback: (Result<Profile>) -> Unit) {
        val app = ctx.applicationContext
        runAsync(callback) {
            val u = checkCredentials(username, password)
            val res = post("/rest/v1/rpc/orbit_register", JSONObject().put("p_username", u).put("p_password", password), null)
            if (!res.ok) throw errorOf(res, registering = true)
            passwordSignIn(app, u, password)
        }
    }

    fun login(ctx: Context, username: String, password: String, callback: (Result<Profile>) -> Unit) {
        val app = ctx.applicationContext
        runAsync(callback) {
            val u = checkCredentials(username, password)
            passwordSignIn(app, u, password)
        }
    }

    /**
     * Signs in with a Google ID token (from Credential Manager). [fallbackName] is shown when the
     * account has no ORBİT username yet.
     */
    fun loginWithGoogleIdToken(
        ctx: Context,
        idToken: String,
        fallbackName: String? = null,
        callback: (Result<Profile>) -> Unit,
    ) {
        val app = ctx.applicationContext
        runAsync(callback) {
            val res = post(
                "/auth/v1/token?grant_type=id_token",
                JSONObject().put("provider", "google").put("id_token", idToken),
                null,
            )
            if (!res.ok) throw errorOf(res, registering = false)
            val json = parseObject(res.body) ?: throw AccountException(ErrorKind.UNKNOWN, "bad token response")
            val meta = json.optJSONObject("user")?.optJSONObject("user_metadata")
            val guess = firstNonBlank(
                meta?.optString("full_name"),
                meta?.optString("name"),
                fallbackName,
                json.optJSONObject("user")?.optString("email")?.substringBefore('@'),
            ) ?: ""
            saveSession(app, json, username = guess, google = true)
            // The ORBİT username (if the account has one) wins over the Google name
            try {
                infoSync(app)
            } catch (e: AccountException) {
                if (e.kind == ErrorKind.SIGNED_OUT) throw e
            } catch (e: IOException) {
                // Signed in; the details can be loaded later
            }
            notifyChanged(true)
            profile(app) ?: throw AccountException(ErrorKind.SIGNED_OUT)
        }
    }

    /**
     * Refreshes the access token when it is about to expire. Succeeds with false when signed out.
     * A refresh token the server refuses (4xx) signs the user out.
     */
    fun refreshIfNeeded(ctx: Context, callback: ((Result<Boolean>) -> Unit)? = null) {
        val app = ctx.applicationContext
        val cb: (Result<Boolean>) -> Unit = callback ?: { _: Result<Boolean> -> }
        runAsync(cb) {
            if (!isSignedIn(app)) false else {
                refreshSync(app, force = false)
                isSignedIn(app)
            }
        }
    }

    /** Reloads the username and the Google flag from the server. */
    fun fetchInfo(ctx: Context, callback: (Result<Profile>) -> Unit) {
        val app = ctx.applicationContext
        runAsync(callback) {
            if (!isSignedIn(app)) throw AccountException(ErrorKind.SIGNED_OUT)
            infoSync(app)
            profile(app) ?: throw AccountException(ErrorKind.SIGNED_OUT)
        }
    }

    /** Tells the server (errors ignored), then forgets the local session. */
    fun logout(ctx: Context, callback: (() -> Unit)? = null) {
        val app = ctx.applicationContext
        executor.execute {
            val token = prefs(app).getString(K_ACCESS, null)
            if (!token.isNullOrEmpty()) {
                try {
                    post("/auth/v1/logout", JSONObject(), token, LOGOUT_TIMEOUT_MS)
                } catch (e: Exception) {
                    // Offline or already expired: signing out locally is enough
                }
            }
            val wasSignedIn = isSignedIn(app)
            clearSession(app)
            main.post {
                if (wasSignedIn) fireListeners(false)
                callback?.invoke()
            }
        }
    }

    /* ---------------- Internals (background thread only) ---------------- */

    private fun <T> runAsync(callback: (Result<T>) -> Unit, block: () -> T) {
        executor.execute {
            val result: Result<T> = try {
                Result.success(block())
            } catch (e: AccountException) {
                Result.failure(e)
            } catch (e: IOException) {
                Result.failure(AccountException(ErrorKind.NETWORK, e.message))
            } catch (e: Exception) {
                Result.failure(AccountException(ErrorKind.UNKNOWN, e.message))
            }
            main.post { callback(result) }
        }
    }

    private fun checkCredentials(username: String, password: String): String {
        val u = normalizeUsername(username)
        if (!isValidUsername(u)) throw AccountException(ErrorKind.BAD_USERNAME)
        if (!isValidPassword(password)) throw AccountException(ErrorKind.BAD_PASSWORD)
        return u
    }

    private fun passwordSignIn(app: Context, username: String, password: String): Profile {
        val res = post(
            "/auth/v1/token?grant_type=password",
            JSONObject().put("email", "$username@$EMAIL_DOMAIN").put("password", password),
            null,
        )
        if (!res.ok) throw errorOf(res, registering = false)
        val json = parseObject(res.body) ?: throw AccountException(ErrorKind.UNKNOWN, "bad token response")
        saveSession(app, json, username = username, google = false)
        // Best effort: learn whether Google is linked too
        try {
            infoSync(app)
        } catch (e: AccountException) {
            if (e.kind == ErrorKind.SIGNED_OUT) throw e
        } catch (e: IOException) {
            // Signed in; the details can be loaded later
        }
        notifyChanged(true)
        return profile(app) ?: throw AccountException(ErrorKind.SIGNED_OUT)
    }

    /** Calls orbit_account_info and stores username / google. */
    private fun infoSync(app: Context) {
        refreshSync(app, force = false)
        val token = prefs(app).getString(K_ACCESS, null)
            ?: throw AccountException(ErrorKind.SIGNED_OUT)
        var res = post("/rest/v1/rpc/orbit_account_info", JSONObject(), token)
        if (res.code == 401) {
            // The token may have been revoked early: refresh once and retry
            refreshSync(app, force = true)
            val again = prefs(app).getString(K_ACCESS, null) ?: throw AccountException(ErrorKind.SIGNED_OUT)
            res = post("/rest/v1/rpc/orbit_account_info", JSONObject(), again)
        }
        if (!res.ok) throw errorOf(res, registering = false)
        val json = parseObject(res.body) ?: return
        val edit = prefs(app).edit()
        val name = json.optString("username", "").let { if (json.isNull("username")) "" else it.trim() }
        if (name.isNotEmpty()) edit.putString(K_USERNAME, name)
        if (json.has("google") && !json.isNull("google")) edit.putBoolean(K_GOOGLE, json.optBoolean("google", false))
        edit.apply()
    }

    private fun refreshSync(app: Context, force: Boolean) {
        val p = prefs(app)
        val refresh = p.getString(K_REFRESH, null)
        if (refresh.isNullOrEmpty()) throw AccountException(ErrorKind.SIGNED_OUT)
        val now = System.currentTimeMillis() / 1000L
        val expiresAt = p.getLong(K_EXPIRES, 0L)
        if (!force && expiresAt - now > REFRESH_MARGIN_S && !p.getString(K_ACCESS, null).isNullOrEmpty()) return

        val res = post("/auth/v1/token?grant_type=refresh_token", JSONObject().put("refresh_token", refresh), null)
        if (res.code in 400..499) {
            // Refresh token refused: the session is over
            val wasSignedIn = isSignedIn(app)
            clearSession(app)
            if (wasSignedIn) notifyChanged(false)
            throw AccountException(ErrorKind.SIGNED_OUT, messageOf(res.body))
        }
        if (!res.ok) throw errorOf(res, registering = false)
        val json = parseObject(res.body) ?: throw AccountException(ErrorKind.UNKNOWN, "bad refresh response")
        saveSession(
            app,
            json,
            username = p.getString(K_USERNAME, "") ?: "",
            google = p.getBoolean(K_GOOGLE, false),
        )
    }

    private fun saveSession(app: Context, json: JSONObject, username: String, google: Boolean) {
        val access = json.optString("access_token", "")
        val refresh = json.optString("refresh_token", "")
        val userId = json.optJSONObject("user")?.optString("id", "").orEmpty()
            .ifEmpty { prefs(app).getString(K_USER_ID, "") ?: "" }
        if (access.isEmpty() || refresh.isEmpty() || userId.isEmpty()) {
            throw AccountException(ErrorKind.UNKNOWN, "incomplete session")
        }
        val now = System.currentTimeMillis() / 1000L
        val expiresAt = when {
            json.has("expires_at") && !json.isNull("expires_at") -> json.optLong("expires_at", 0L)
            else -> 0L
        }.let { if (it > 0L) it else now + json.optLong("expires_in", 3600L) }

        prefs(app).edit()
            .putString(K_ACCESS, access)
            .putString(K_REFRESH, refresh)
            .putLong(K_EXPIRES, expiresAt)
            .putString(K_USER_ID, userId)
            .putString(K_USERNAME, username)
            .putBoolean(K_GOOGLE, google)
            .commit()
    }

    private fun clearSession(app: Context) {
        prefs(app).edit().clear().commit()
    }

    private fun notifyChanged(signedIn: Boolean) {
        main.post { fireListeners(signedIn) }
    }

    private fun fireListeners(signedIn: Boolean) {
        for (l in listeners) {
            try {
                l.onAccountChanged(signedIn)
            } catch (e: Exception) {
                // One broken listener must not stop the others
            }
        }
    }

    /* ---------------- HTTP ---------------- */

    private class Response(val code: Int, val body: String) {
        val ok: Boolean get() = code in 200..299
    }

    @Throws(IOException::class)
    private fun post(path: String, body: JSONObject, bearer: String?, timeoutMs: Int = TIMEOUT_MS): Response {
        val conn = URL(BASE_URL + path).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = "POST"
            conn.connectTimeout = timeoutMs
            conn.readTimeout = timeoutMs
            conn.doOutput = true
            conn.doInput = true
            conn.useCaches = false
            // A publishable (sb_...) key goes only in "apikey", never as a Bearer token
            conn.setRequestProperty("apikey", PUBLISHABLE_KEY)
            conn.setRequestProperty("Content-Type", "application/json")
            conn.setRequestProperty("Accept", "application/json")
            if (!bearer.isNullOrEmpty()) conn.setRequestProperty("Authorization", "Bearer $bearer")
            val bytes = body.toString().toByteArray(Charsets.UTF_8)
            conn.setFixedLengthStreamingMode(bytes.size)
            conn.outputStream.use { it.write(bytes) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            return Response(code, text)
        } finally {
            conn.disconnect()
        }
    }

    private fun parseObject(body: String): JSONObject? {
        val t = body.trim()
        return try {
            when {
                t.startsWith("{") -> JSONObject(t)
                t.startsWith("[") -> JSONArray(t).optJSONObject(0)
                else -> null
            }
        } catch (e: JSONException) {
            null
        }
    }

    /** The server's message from message / msg / error_description / error. */
    private fun messageOf(body: String): String {
        val json = parseObject(body) ?: return body
        for (key in listOf("message", "msg", "error_description", "error")) {
            if (json.has(key) && !json.isNull(key)) {
                val v = json.opt(key)
                if (v is String && v.isNotBlank()) return v
                if (v is JSONObject) {
                    val inner = v.optString("message", "")
                    if (inner.isNotBlank()) return inner
                }
            }
        }
        return body
    }

    private fun errorOf(res: Response, registering: Boolean): AccountException {
        val msg = messageOf(res.body)
        val lower = (msg + " " + res.body).lowercase(java.util.Locale.ROOT)
        val kind = when {
            "bad_username" in lower -> ErrorKind.BAD_USERNAME
            "bad_password" in lower -> ErrorKind.BAD_PASSWORD
            "username_taken" in lower -> ErrorKind.USERNAME_TAKEN
            "rate_limited" in lower -> ErrorKind.RATE_LIMITED
            "invalid login credentials" in lower -> ErrorKind.INVALID_CREDENTIALS
            res.code == 429 -> if (registering) ErrorKind.RATE_LIMITED else ErrorKind.TOO_MANY_REQUESTS
            else -> ErrorKind.UNKNOWN
        }
        return AccountException(kind, "HTTP ${res.code}: $msg")
    }

    private fun firstNonBlank(vararg values: String?): String? =
        values.firstOrNull { !it.isNullOrBlank() }?.trim()
}
