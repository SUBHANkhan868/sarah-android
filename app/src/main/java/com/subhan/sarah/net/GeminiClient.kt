package com.subhan.sarah.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

class GeminiException(message: String, val httpCode: Int = 0) : Exception(message)

/** role = "user" | "model" */
data class GeminiTurn(val role: String, val text: String)

class GeminiClient {

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private val base = "https://generativelanguage.googleapis.com/v1beta"
    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private fun cleanModel(model: String) = model.trim().removePrefix("models/")

    /** Returns model ids (without the "models/" prefix) that support generateContent. */
    suspend fun listModels(apiKey: String): List<String> = withContext(Dispatchers.IO) {
        requireKey(apiKey)
        val result = LinkedHashSet<String>()
        var pageToken: String? = null
        var pages = 0
        do {
            val url = buildString {
                append("$base/models?pageSize=200")
                if (pageToken != null) append("&pageToken=$pageToken")
            }
            val request = Request.Builder().url(url).header("x-goog-api-key", apiKey.trim()).get().build()
            val (code, body) = execute(request)
            if (code !in 200..299) throw mapError(code, body, null)
            val json = JSONObject(body)
            val arr = json.optJSONArray("models") ?: JSONArray()
            for (i in 0 until arr.length()) {
                val m = arr.getJSONObject(i)
                val methods = m.optJSONArray("supportedGenerationMethods")
                var supports = false
                if (methods != null) for (j in 0 until methods.length()) {
                    if (methods.getString(j) == "generateContent") supports = true
                }
                if (supports) result.add(m.getString("name").removePrefix("models/"))
            }
            pageToken = json.optString("nextPageToken").takeIf { it.isNotBlank() }
            pages++
        } while (pageToken != null && pages < 5)
        result.filter { it.startsWith("gemini") || it.startsWith("gemma") }.sorted()
    }

    suspend fun generate(
        apiKey: String,
        model: String,
        system: String?,
        turns: List<GeminiTurn>,
        json: Boolean = true,
        temperature: Double = 0.8
    ): String = withContext(Dispatchers.IO) {
        requireKey(apiKey)
        val m = cleanModel(model)
        if (m.isBlank()) throw GeminiException("No Gemini model selected. Choose one in Settings.")

        val merged = mergeTurns(turns)
        if (merged.isEmpty()) throw GeminiException("Nothing to send.")

        suspend fun call(useJson: Boolean): Pair<Int, String> {
            val body = JSONObject().apply {
                if (!system.isNullOrBlank()) {
                    put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
                }
                put("contents", JSONArray().also { arr ->
                    merged.forEach { t ->
                        arr.put(
                            JSONObject()
                                .put("role", t.role)
                                .put("parts", JSONArray().put(JSONObject().put("text", t.text)))
                        )
                    }
                })
                put("generationConfig", JSONObject().apply {
                    put("temperature", temperature)
                    if (useJson) put("responseMimeType", "application/json")
                })
            }
            val request = Request.Builder()
                .url("$base/models/$m:generateContent")
                .header("x-goog-api-key", apiKey.trim())
                .post(body.toString().toRequestBody(jsonType))
                .build()
            return execute(request)
        }

        var (code, response) = call(json)
        // Some models (e.g. Gemma) don't support JSON mode -> retry in plain mode.
        if (json && code == 400 && Regex("mime|json mode|response_mime", RegexOption.IGNORE_CASE).containsMatchIn(response)) {
            val retry = call(false)
            code = retry.first
            response = retry.second
        }
        if (code !in 200..299) throw mapError(code, response, m)
        parseText(response)
    }

    /** Validates key + model. Returns a human-readable report or throws GeminiException. */
    suspend fun testConnection(apiKey: String, model: String): String {
        val models = listModels(apiKey)
        val m = cleanModel(model)
        val known = models.contains(m)
        generate(apiKey, m, null, listOf(GeminiTurn("user", "Reply with the single word: OK")), json = false, temperature = 0.0)
        return if (known) {
            "Connected. API key is valid and '$m' works (${models.size} models available)."
        } else {
            "Connected. '$m' responded correctly (it is not in the public model list, so it may be an alias)."
        }
    }

    // ---- helpers -------------------------------------------------------------------------

    private fun requireKey(key: String) {
        if (key.isBlank()) throw GeminiException("Enter your Google AI API key first.")
    }

    private fun mergeTurns(turns: List<GeminiTurn>): List<GeminiTurn> {
        val out = ArrayList<GeminiTurn>()
        for (t in turns) {
            if (t.text.isBlank()) continue
            if (out.isEmpty() && t.role != "user") continue // conversation must start with user
            if (out.isNotEmpty() && out.last().role == t.role) {
                out[out.lastIndex] = GeminiTurn(t.role, out.last().text + "\n" + t.text)
            } else out.add(t)
        }
        return out
    }

    private fun execute(request: Request): Pair<Int, String> {
        try {
            http.newCall(request).execute().use { resp ->
                return resp.code to (resp.body?.string() ?: "")
            }
        } catch (e: UnknownHostException) {
            throw GeminiException("No internet connection. Check your network and try again.")
        } catch (e: SocketTimeoutException) {
            throw GeminiException("Gemini took too long to respond. Please try again.")
        } catch (e: IOException) {
            throw GeminiException("Network error: ${e.message ?: "unknown"}")
        }
    }

    private fun errorMessage(body: String): String = try {
        JSONObject(body).getJSONObject("error").optString("message", "")
    } catch (e: JSONException) {
        ""
    }

    private fun mapError(code: Int, body: String, model: String?): GeminiException {
        val raw = errorMessage(body)
        val msg = when {
            code == 400 && raw.contains("API key", true) -> "The API key is not valid. Generate a new one at aistudio.google.com/apikey."
            code == 400 -> "Gemini rejected the request: ${raw.ifBlank { "bad request" }}"
            code == 401 || code == 403 -> "Access denied (${raw.ifBlank { "check that the key is enabled for the Generative Language API" }})."
            code == 404 -> "Model '${model ?: "?"}' was not found or has been deprecated. Pick another model in Settings (try 'gemini-flash-latest')."
            code == 429 -> "Gemini quota / rate limit reached. Wait a moment or switch to another model."
            code >= 500 -> "Gemini is temporarily unavailable (HTTP $code). Try again shortly."
            else -> "Gemini error $code: ${raw.ifBlank { "unknown" }}"
        }
        return GeminiException(msg, code)
    }

    private fun parseText(body: String): String {
        val json = JSONObject(body)
        val candidates = json.optJSONArray("candidates")
        if (candidates == null || candidates.length() == 0) {
            val reason = json.optJSONObject("promptFeedback")?.optString("blockReason").orEmpty()
            throw GeminiException(if (reason.isNotBlank()) "Gemini blocked this request ($reason)." else "Gemini returned an empty response.")
        }
        val parts = candidates.getJSONObject(0).optJSONObject("content")?.optJSONArray("parts") ?: JSONArray()
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val p = parts.getJSONObject(i)
            if (p.optBoolean("thought", false)) continue
            sb.append(p.optString("text", ""))
        }
        return sb.toString()
    }
}
