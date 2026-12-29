package com.boat.dashcamcompanion.account

import android.content.Context
import android.util.Log
import com.boat.dashcamcompanion.net.LogRedact
import com.boat.dashcamcompanion.BuildConfig
import com.boat.dashcamcompanion.net.InternetConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection

/**
 * boAt account login with OTP - boAt Unified App API ("Mobile API Collection", Postman):
 *   POST /auth/otp            {"mobile","countryCode"}           → OTP by SMS
 *   POST /auth/login/mobile   {"mobile","countryCode","otp"}     → access + refresh token (login/register)
 *   POST /auth/email/otp      {"email"}                          → OTP by email
 *   POST /auth/email/verify   {"email","otp"}                    → tokens
 *   POST /auth/refresh        {"refreshToken"}                   → new access token
 *   GET  /users/self          (Bearer)                           → profile
 *   DELETE /users             (Bearer) {"mobile","countryCode"}  → delete account
 * Base URL: BuildConfig.BOAT_UNIFIED_URL (local.properties "boat.unifiedUrl", default = dev server).
 * No API key is needed for these calls. Uses InternetConnection, so it works while on the dashcam Wi-Fi.
 */
object BoatAuth {
    private const val TAG = "BoatAuth"
    private const val PREFS = "boat_account"
    private const val COUNTRY = "+91"

    val configured get() = BuildConfig.BOAT_UNIFIED_URL.isNotBlank()

    sealed class Result {
        data class Ok(val userId: String, val token: String, val newUser: Boolean) : Result()
        data class Failed(val message: String) : Result()
    }

    // ------------------------------------------------------------------ OTP by SMS
    suspend fun sendOtp(context: Context, mobile10: String): String? = withContext(Dispatchers.IO) {
        try {
            val (code, body) = call(context, "POST", "/auth/otp",
                JSONObject().put("mobile", mobile10).put("countryCode", COUNTRY), auth = false)
            if (code in 200..299) null else "Could not send OTP: ${message(body, code)}"
        } catch (e: Exception) {
            logFailure("sendOtp", e); noConnection(e)
        }
    }

    suspend fun verifyOtp(context: Context, mobile10: String, otp: String): Result = withContext(Dispatchers.IO) {
        try {
            val (code, body) = call(context, "POST", "/auth/login/mobile",
                JSONObject().put("mobile", mobile10).put("countryCode", COUNTRY).put("otp", otp), auth = false)
            finishLogin(context, code, body, "mobile", mobile10)
        } catch (e: Exception) {
            logFailure("verifyOtp", e); Result.Failed(noConnection(e))
        }
    }

    // ------------------------------------------------------------------ OTP by email
    suspend fun sendEmailOtp(context: Context, email: String): String? = withContext(Dispatchers.IO) {
        try {
            val (code, body) = call(context, "POST", "/auth/email/otp", JSONObject().put("email", email), auth = false)
            if (code in 200..299) null else "Could not send OTP: ${message(body, code)}"
        } catch (e: Exception) {
            logFailure("sendEmailOtp", e); noConnection(e)
        }
    }

    suspend fun verifyEmailOtp(context: Context, email: String, otp: String): Result = withContext(Dispatchers.IO) {
        try {
            val (code, body) = call(context, "POST", "/auth/email/verify",
                JSONObject().put("email", email).put("otp", otp), auth = false)
            finishLogin(context, code, body, "email", email)
        } catch (e: Exception) {
            logFailure("verifyEmailOtp", e); Result.Failed(noConnection(e))
        }
    }

    /** Reads the tokens from a login answer (field names searched anywhere in the JSON). */
    private fun finishLogin(context: Context, code: Int, body: String, kind: String, who: String): Result {
        val j = try { JSONObject(body) } catch (_: Exception) { null }
        if (code !in 200..299 || j == null) {
            val msg = message(body, code)
            return if (code in 400..499 && (msg.contains("otp", true) || msg.contains("invalid", true) || msg.contains("expired", true)))
                Result.Failed("Wrong OTP, please try again") else Result.Failed("Verification failed: $msg")
        }
        val access = find(j, "accessToken", "access_token", "token")
        val refresh = find(j, "refreshToken", "refresh_token")
        val userId = find(j, "userId", "user_id", "id", "_id")
        if (access.isNullOrBlank()) return Result.Failed("Verification failed: no login token in the answer")
        val newUser = find(j, "isNewUser", "newUser")?.equals("true", true) == true
        prefs(context).edit().putString("token", access).putString("refresh", refresh).putString("user_id", userId)
            .putString(kind, who).apply()
        return Result.Ok(userId.orEmpty(), access, newUser)
    }

    // ------------------------------------------------------------------ account
    fun isLoggedIn(c: Context) = !prefs(c).getString("token", null).isNullOrBlank()
    fun userId(c: Context) = prefs(c).getString("user_id", null)
    fun logout(c: Context) = prefs(c).edit().clear().apply()

    /** GET /users/self → (first name + last name, email) or null. */
    suspend fun profile(context: Context): Pair<String, String>? = withContext(Dispatchers.IO) {
        try {
            val (code, body) = call(context, "GET", "/users/self", null, auth = true)
            if (code !in 200..299) return@withContext null
            val j = JSONObject(body)
            val name = listOfNotNull(find(j, "firstName"), find(j, "lastName")).filter { it.isNotBlank() && it != "null" }.joinToString(" ")
            name to (find(j, "email") ?: "")
        } catch (e: Exception) { logFailure("profile", e); null }
    }

    suspend fun deleteAccount(context: Context): String? = withContext(Dispatchers.IO) {
        val mobile = prefs(context).getString("mobile", null)
        try {
            val body = JSONObject().put("countryCode", COUNTRY).apply { if (mobile != null) put("mobile", mobile) }
            val (code, resp) = call(context, "DELETE", "/users", body, auth = true)
            if (code in 200..299) { logout(context); null } else "Could not delete the account: ${message(resp, code)}"
        } catch (e: Exception) {
            logFailure("deleteAccount", e); noConnection(e)
        }
    }

    // ------------------------------------------------------------------ HTTP
    /** Sends a request; on 401 with a saved refresh token, refreshes once and repeats. */
    private fun call(context: Context, method: String, path: String, json: JSONObject?, auth: Boolean): Pair<Int, String> {
        val first = send(context, method, path, json, auth)
        if (auth && first.first == 401 && refreshToken(context)) return send(context, method, path, json, auth)
        return first
    }

    private fun send(context: Context, method: String, path: String, json: JSONObject?, auth: Boolean): Pair<Int, String> {
        val conn = InternetConnection.open(context, BuildConfig.BOAT_UNIFIED_URL.trimEnd('/') + path)
        conn.requestMethod = method
        conn.connectTimeout = 10_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("Accept", "application/json")
        if (auth) prefs(context).getString("token", null)?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
        if (json != null) {
            conn.setRequestProperty("Content-Type", "application/json")
            conn.doOutput = true
            conn.outputStream.use { it.write(json.toString().toByteArray()) }
        }
        return try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.readText().orEmpty()
            Log.d(TAG, "$method $path → $code")     // no numbers, OTPs or tokens in the log
            code to body
        } finally { conn.disconnect() }
    }

    private fun refreshToken(context: Context): Boolean {
        val rt = prefs(context).getString("refresh", null) ?: return false
        return try {
            val (code, body) = send(context, "POST", "/auth/refresh", JSONObject().put("refreshToken", rt), auth = false)
            val access = if (code in 200..299) find(JSONObject(body), "accessToken", "access_token", "token") else null
            if (access.isNullOrBlank()) false else {
                prefs(context).edit().putString("token", access)
                    .apply { find(JSONObject(body), "refreshToken", "refresh_token")?.let { putString("refresh", it) } }.apply()
                true
            }
        } catch (e: Exception) { false }
    }

    // ------------------------------------------------------------------ helpers
    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** First value of any of [keys], searched through nested objects/arrays (e.g. {"data":{"accessToken":…}}). */
    private fun find(o: Any?, vararg keys: String): String? {
        when (o) {
            is JSONObject -> {
                for (k in keys) if (o.has(k) && o.opt(k) !is JSONObject && o.opt(k) !is JSONArray && !o.isNull(k)) return o.opt(k).toString()
                for (k in o.keys()) find(o.opt(k), *keys)?.let { return it }
            }
            is JSONArray -> for (i in 0 until o.length()) find(o.opt(i), *keys)?.let { return it }
        }
        return null
    }

    private fun message(body: String, code: Int): String {
        val m = try { find(JSONObject(body), "message", "error", "msg") } catch (_: Exception) { null }
        return (m ?: "error $code").take(120)
    }

    /** Error messages and stack traces can quote the server's answer, so tokens are masked. */
    private fun logFailure(what: String, e: Exception) {
        Log.w(TAG, "$what failed: ${e.javaClass.simpleName}: ${LogRedact.text(e.message)}\n${LogRedact.text(Log.getStackTraceString(e))}")
    }

    private fun noConnection(e: Exception): String = when (e) {
        is java.net.UnknownHostException -> "No internet connection (server not found). Check mobile data or Wi-Fi."
        is java.net.SocketTimeoutException -> "The login server is not answering. Please try again."
        is javax.net.ssl.SSLException -> "Secure connection failed (${e.javaClass.simpleName})."
        else -> "No connection to the login server (${e.javaClass.simpleName}: ${e.message?.take(60) ?: ""})."
    }
}
