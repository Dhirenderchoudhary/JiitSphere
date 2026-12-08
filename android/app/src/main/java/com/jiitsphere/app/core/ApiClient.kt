package com.jiitsphere.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

sealed class ApiError(message: String) : Exception(message) {
    data object SessionExpired : ApiError("Your session has ended. Please sign in again.")
    class Server(message: String) : ApiError(message)
    data object Offline : ApiError("You appear to be offline. Check your connection and try again.")
    data object Timeout : ApiError("The server is taking too long to respond. It may be waking up, try again in a moment.")
    data object InvalidResponse : ApiError("The server sent an unexpected response.")

    companion object {
        /** 401, or a 404 saying the portal session is gone, both mean the student must sign in again. */
        fun classify(status: Int, message: String?): ApiError? {
            if (status == 401) return SessionExpired
            if (status == 404 && message?.contains("portal session not found", ignoreCase = true) == true) return SessionExpired
            if (status !in 200..299) return Server(message?.takeIf { it.isNotEmpty() } ?: "Request failed (HTTP $status).")
            return null
        }
    }
}

class ApiClient(
    private val base: HttpUrl = "https://jiitsphere.onrender.com/api/v1/".toHttpUrl(),
    private val http: OkHttpClient = defaultHttp,
) {
    companion object {
        val SITE = "https://jiitsphere.com"
        private val JSON_TYPE = "application/json".toMediaType()
        val defaultHttp: OkHttpClient = OkHttpClient.Builder()
            .callTimeout(60, TimeUnit.SECONDS)
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    private fun request(path: String, query: Map<String, String?>, token: String?, method: String, body: Map<String, Any?>?): Request {
        val url = base.newBuilder().apply {
            addPathSegments(path)
            query.toSortedMap().forEach { (k, v) -> if (!v.isNullOrEmpty()) addQueryParameter(k, v) }
        }.build()
        val b = Request.Builder().url(url)
        if (token != null) b.header("Authorization", "Bearer $token")
        if (method == "POST") b.post(toJson(body ?: emptyMap<String, Any?>()).toString().toRequestBody(JSON_TYPE)) else b.get()
        return b.build()
    }

    private fun toJson(value: Any?): kotlinx.serialization.json.JsonElement = when (value) {
        null -> kotlinx.serialization.json.JsonNull
        is kotlinx.serialization.json.JsonElement -> value
        is Map<*, *> -> JsonObject(buildMap<String, kotlinx.serialization.json.JsonElement> { value.forEach { (k, v) -> put(k.toString(), toJson(v)) } })
        is Boolean -> JsonPrimitive(value)
        is Number -> JsonPrimitive(value)
        else -> JsonPrimitive(value.toString())
    }

    private suspend fun perform(req: Request, retries: Int): Pair<ByteArray, okhttp3.Response> = withContext(Dispatchers.IO) {
        var attempt = 0
        while (true) {
            try {
                val resp = http.newCall(req).execute()
                val bytes = resp.use { it.body?.bytes() ?: ByteArray(0) }
                return@withContext bytes to resp
            } catch (e: IOException) {
                val retryable = e is SocketTimeoutException || e.message?.contains("reset", true) == true
                if (attempt < retries && retryable) {
                    attempt++
                    delay(300L * attempt)
                    continue
                }
                throw when (e) {
                    is SocketTimeoutException -> ApiError.Timeout
                    is UnknownHostException -> ApiError.Offline
                    else -> if (e.message?.contains("Canceled", true) == true) kotlinx.coroutines.CancellationException("canceled") else ApiError.Offline
                }
            }
        }
        @Suppress("UNREACHABLE_CODE")
        error("unreachable")
    }

    /** Returns the whole `{success, data, pagination}` envelope. */
    suspend fun envelope(
        path: String,
        query: Map<String, String?> = emptyMap(),
        token: String? = null,
        method: String = "GET",
        body: Map<String, Any?>? = null,
    ): J {
        val (bytes, resp) = perform(request(path, query, token, method, body), if (method == "GET") 1 else 0)
        val root = parseJson(bytes.toString(Charsets.UTF_8))
        ApiError.classify(resp.code, root["message"].str)?.let { throw it }
        if (root.isNull) throw ApiError.InvalidResponse
        return root
    }

    suspend fun json(
        path: String,
        query: Map<String, String?> = emptyMap(),
        token: String? = null,
        method: String = "GET",
        body: Map<String, Any?>? = null,
    ): J {
        val root = envelope(path, query, token, method, body)
        return if (root["data"].isNull) root else root["data"]
    }

    suspend fun raw(path: String, query: Map<String, String?> = emptyMap(), token: String?): Pair<ByteArray, String> {
        val (bytes, resp) = perform(request(path, query, token, "GET", null), 1)
        if (resp.code in 200..299) return bytes to (resp.header("Content-Type") ?: "")
        throw ApiError.classify(resp.code, parseJson(bytes.toString(Charsets.UTF_8))["message"].str) ?: ApiError.InvalidResponse
    }

    suspend fun site(path: String): ByteArray = withContext(Dispatchers.IO) {
        try {
            http.newCall(Request.Builder().url(SITE + path).build()).execute().use { it.body?.bytes() ?: ByteArray(0) }
        } catch (e: IOException) {
            throw ApiError.Offline
        }
    }
}
