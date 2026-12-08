package com.githubhub.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class GitHubApiException(message: String, val code: Int = -1) : Exception(message)

/** Mengembalikan null jika field tidak ada atau bernilai null di JSON. */
internal fun JSONObject.stringOrNull(key: String): String? =
    if (isNull(key)) null else optString(key).takeIf { it.isNotBlank() && it != "null" }

/** Helper HTTP tunggal untuk semua panggilan GitHub. Token tidak pernah dicatat ke log. */
internal object GitHubHttp {

    fun get(url: String, token: String?): String =
        send(url, "GET", token, null, "application/vnd.github+json")

    fun delete(url: String, token: String): String =
        send(url, "DELETE", token, null, "application/vnd.github+json")

    fun postForm(url: String, form: String): String =
        send(url, "POST", null, form, "application/json", "application/x-www-form-urlencoded")

    fun postJson(url: String, token: String, json: String): String =
        send(url, "POST", token, json, "application/vnd.github+json", "application/json")

    /** Mengirim JSON dengan method apa pun (PATCH, PUT, dll.). */
    fun requestJson(method: String, url: String, token: String, json: String): String =
        send(url, method, token, json, "application/vnd.github+json", "application/json")

    /** Mengunduh isi file mentah (raw). Dipakai untuk file biner dan file besar. */
    fun getBytes(url: String, token: String): ByteArray {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 60_000
            setRequestProperty("Accept", "application/vnd.github.raw")
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "GitHubHub-Android")
            setRequestProperty("Authorization", "Bearer $token")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                val text = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (code == 401) throw GitHubApiException("Sesi login tidak valid. Silakan login ulang.", code)
                throw GitHubApiException(errorMessage(text, code), code)
            }
            return conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    fun parseObject(text: String): JSONObject =
        try {
            JSONObject(text)
        } catch (e: Exception) {
            throw GitHubApiException("Respons GitHub tidak valid")
        }

    fun parseArray(text: String): JSONArray =
        try {
            JSONArray(text)
        } catch (e: Exception) {
            throw GitHubApiException("Respons GitHub tidak valid")
        }

    private fun send(
        url: String,
        method: String,
        token: String?,
        body: String?,
        accept: String,
        contentType: String = "application/x-www-form-urlencoded",
    ): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Accept", accept)
            setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            setRequestProperty("User-Agent", "GitHubHub-Android")
            if (token != null) setRequestProperty("Authorization", "Bearer $token")
            if (body != null) {
                doOutput = true
                setRequestProperty("Content-Type", contentType)
                outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            when (code) {
                in 200..299 -> return text
                401 -> throw GitHubApiException("Sesi login tidak valid. Silakan login ulang.", code)
                403 -> throw GitHubApiException("Akses ditolak atau batas API tercapai. Coba lagi nanti.", code)
                404 -> throw GitHubApiException("Data tidak ditemukan.", code)
                else -> throw GitHubApiException(errorMessage(text, code), code)
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun errorMessage(text: String, code: Int): String {
        val json = try { JSONObject(text) } catch (e: Exception) { return "Permintaan gagal (HTTP $code)" }
        val detail = json.optJSONArray("errors")?.optJSONObject(0)?.optString("message")
        val message = json.optString("message")
        // Endpoint OAuth (Device Flow) memakai error_description, bukan message.
        val oauth = json.optString("error_description")
        return detail?.takeIf { it.isNotBlank() }
            ?: message.takeIf { it.isNotBlank() }
            ?: oauth.takeIf { it.isNotBlank() }
            ?: "Permintaan gagal (HTTP $code)"
    }
}
