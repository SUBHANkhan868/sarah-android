package com.subhan.sarah.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

class ElevenLabsException(message: String, val quotaOrAuth: Boolean = false) : Exception(message)

class ElevenLabsClient(private val cacheDir: File) {

    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** Synthesizes [text] to an MP3 file in the cache dir. Caller deletes the file after playback. */
    suspend fun synthesize(apiKey: String, voiceId: String, modelId: String, text: String): File =
        withContext(Dispatchers.IO) {
            if (apiKey.isBlank()) throw ElevenLabsException("ElevenLabs API key is empty.", true)
            if (voiceId.isBlank()) throw ElevenLabsException("Voice ID is empty.")
            val payload = JSONObject().apply {
                put("text", text)
                put("model_id", modelId.ifBlank { "eleven_multilingual_v2" })
                put("voice_settings", JSONObject().apply {
                    put("stability", 0.5)
                    put("similarity_boost", 0.8)
                    put("style", 0.15)
                    put("use_speaker_boost", true)
                })
            }
            val request = Request.Builder()
                .url("https://api.elevenlabs.io/v1/text-to-speech/${voiceId.trim()}?output_format=mp3_44100_128")
                .header("xi-api-key", apiKey.trim())
                .header("Accept", "audio/mpeg")
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            try {
                http.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        throw mapError(resp.code, body)
                    }
                    val bytes = resp.body?.bytes() ?: throw ElevenLabsException("Empty audio response.")
                    val file = File.createTempFile("sarah_tts_", ".mp3", cacheDir)
                    file.writeBytes(bytes)
                    file
                }
            } catch (e: ElevenLabsException) {
                throw e
            } catch (e: IOException) {
                throw ElevenLabsException("Network error reaching ElevenLabs: ${e.message ?: "unknown"}")
            }
        }

    private fun mapError(code: Int, body: String): ElevenLabsException {
        var detail = ""
        var status = ""
        try {
            val d = JSONObject(body).opt("detail")
            if (d is JSONObject) {
                detail = d.optString("message")
                status = d.optString("status")
            } else if (d != null) detail = d.toString()
        } catch (_: Exception) {
        }
        val quota = code == 401 || code == 402 || code == 429 ||
            status.contains("quota", true) || detail.contains("quota", true)
        val msg = when {
            status.contains("quota", true) || code == 402 -> "ElevenLabs quota exhausted."
            code == 401 -> "ElevenLabs API key was rejected."
            code == 404 -> "Voice ID not found on your ElevenLabs account."
            code == 422 -> "ElevenLabs rejected the request: ${detail.ifBlank { "invalid voice/model" }}"
            code == 429 -> "ElevenLabs rate limit / concurrency limit reached."
            else -> "ElevenLabs error $code ${detail}".trim()
        }
        return ElevenLabsException(msg, quota)
    }
}
