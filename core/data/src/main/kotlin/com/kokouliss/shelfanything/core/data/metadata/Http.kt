package com.kokouliss.shelfanything.core.data.metadata

import com.kokouliss.shelfanything.core.data.log.AppLog
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** The name the metadata sites see. MusicBrainz refuses requests without one that names the app and a contact. */
internal const val USER_AGENT = "ShelfAnything/0.1 (https://github.com/Kokouliss/Shelf-Anything)"

/**
 * One GET at a time, as a string, or null when the site could not be reached or answered with an
 * error. A site that says it is busy (503, or 429 for too many requests) is asked once more a
 * second later, which is what a person does and what MusicBrainz's answer asks for.
 */
@Singleton
internal class Http @Inject constructor(private val client: OkHttpClient) {

    suspend fun get(url: String, headers: Map<String, String> = emptyMap()): String? =
        send(Request.Builder().url(url).header("User-Agent", USER_AGENT).apply {
            headers.forEach { (name, value) -> header(name, value) }
        }.build())

    /** One POST of a JSON body, for sites with a GraphQL endpoint (AniList). Same retry as [get]. */
    suspend fun postJson(url: String, body: String): String? =
        send(Request.Builder().url(url).header("User-Agent", USER_AGENT).header("Accept", "application/json")
            .post(body.toRequestBody("application/json".toMediaType())).build())

    private suspend fun send(request: Request): String? = withContext(Dispatchers.IO) {
        val label = "${request.method} ${AppLog.redact(request.url.toString())}"
        for (attempt in 1..2) {
            val started = System.currentTimeMillis()
            val (code, body) = try {
                client.newCall(request).execute().use { response -> response.code to response.body.string() }
            } catch (e: IOException) {
                AppLog.w(TAG, "$label: could not reach the site", e)
                return@withContext null
            }
            val ms = System.currentTimeMillis() - started
            if (code in 200..299) {
                AppLog.d(TAG, "$label: $code in $ms ms")
                return@withContext body
            }
            AppLog.w(TAG, "$label: $code in $ms ms: ${body.take(200).replace(Regex("\\s+"), " ").trim()}")
            if (attempt == 1 && (code == 429 || code == 503)) delay(RETRY_AFTER_MS) else return@withContext null
        }
        null
    }

    private companion object {
        const val TAG = "Http"
        const val RETRY_AFTER_MS = 1_100L
    }
}

/** Reads any JSON the sites send; unknown fields are kept as text for the details list. */
internal val json = Json { ignoreUnknownKeys = true; isLenient = true }

internal fun String.toJson(): JsonElement? = try {
    json.parseToJsonElement(this)
} catch (e: IllegalArgumentException) {
    null
}

internal val JsonElement?.obj: JsonObject? get() = (this as? JsonObject)
internal val JsonElement?.array: JsonArray? get() = (this as? JsonArray)
internal operator fun JsonElement?.get(key: String): JsonElement? = obj?.get(key)
internal fun JsonElement?.string(): String? = (this as? JsonPrimitive)?.contentOrNull?.takeIf { it != "null" }
internal fun JsonElement?.int(): Int? = (this as? JsonPrimitive)?.intOrNull
internal fun JsonElement?.double(): Double? = (this as? JsonPrimitive)?.doubleOrNull
internal fun JsonElement?.bool(): Boolean? = (this as? JsonPrimitive)?.booleanOrNull
internal fun JsonElement?.strings(): List<String> = array?.mapNotNull { it.string() }.orEmpty()
internal fun JsonElement?.objects(): List<JsonObject> = array?.mapNotNull { it.obj }.orEmpty()

/** The first four digits of a date like "2004-09-22", or a year on its own. */
internal fun String?.year(): Int? = this?.take(4)?.toIntOrNull()

/** The text of an HTML summary, for sites that send paragraphs with tags. */
internal fun String?.stripHtml(): String =
    this.orEmpty().replace(Regex("<[^>]+>"), "").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&#10;", "\n").trim()

/** The details list keeps only what has a value, in the order given. */
internal fun details(vararg pairs: Pair<String, Any?>): Map<String, String> = buildMap {
    pairs.forEach { (key, value) ->
        val text = when (value) {
            null -> null
            is List<*> -> value.filterNotNull().joinToString(", ").takeIf { it.isNotBlank() }
            else -> value.toString().takeIf { it.isNotBlank() }
        }
        if (text != null) put(key, text)
    }
}
