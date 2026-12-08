package com.githubhub.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class GitHubApiException(message: String, val code: Int = -1) : Exception(message)

/** Helper HTTP tunggal untuk semua panggilan GitHub. Token tidak pernah dicatat ke log. */
internal object GitHubHttp {

    fun get(url: String, token: String?): String =
        send(url, "GET", token, null, "application/vnd.github+json")

    fun postForm(url: String, form: String): String =
        send(url, "POST", null, form, "application/json")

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
                setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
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
                else -> throw GitHubApiException("Permintaan gagal (HTTP $code)", code)
            }
        } finally {
            conn.disconnect()
        }
    }
}
