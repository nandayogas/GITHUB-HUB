package com.githubhub.app.data

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class GitHubApiException(message: String, val code: Int = -1) : Exception(message)

data class DeviceCodeResponse(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val expiresIn: Int,
    val interval: Int,
)

sealed class PollResult {
    data class Success(val accessToken: String) : PollResult()
    object Pending : PollResult()
    object SlowDown : PollResult()
    data class Failed(val reason: String) : PollResult()
}

data class GitHubUser(
    val login: String,
    val name: String?,
    val avatarUrl: String?,
    val htmlUrl: String?,
)

/** Pemanggilan HTTP harus dipanggil dari thread IO (lihat AuthViewModel). */
object GitHubAuthApi {

    private const val DEVICE_CODE_URL = "https://github.com/login/device/code"
    private const val ACCESS_TOKEN_URL = "https://github.com/login/oauth/access_token"
    private const val USER_URL = "https://api.github.com/user"
    private const val GRANT_TYPE = "urn:ietf:params:oauth:grant-type:device_code"

    fun requestDeviceCode(): DeviceCodeResponse {
        val json = request(
            url = DEVICE_CODE_URL,
            method = "POST",
            body = formEncode("client_id" to GitHubConfig.CLIENT_ID, "scope" to GitHubConfig.SCOPE),
            accept = "application/json",
        )
        if (json.has("error")) {
            throw GitHubApiException(json.optString("error_description", "Gagal meminta kode login"))
        }
        return DeviceCodeResponse(
            deviceCode = json.getString("device_code"),
            userCode = json.getString("user_code"),
            verificationUri = json.getString("verification_uri"),
            expiresIn = json.getInt("expires_in"),
            interval = json.optInt("interval", 5),
        )
    }

    fun pollForToken(deviceCode: String): PollResult {
        val json = request(
            url = ACCESS_TOKEN_URL,
            method = "POST",
            body = formEncode(
                "client_id" to GitHubConfig.CLIENT_ID,
                "device_code" to deviceCode,
                "grant_type" to GRANT_TYPE,
            ),
            accept = "application/json",
        )
        if (json.has("access_token")) {
            return PollResult.Success(json.getString("access_token"))
        }
        return when (json.optString("error")) {
            "authorization_pending" -> PollResult.Pending
            "slow_down" -> PollResult.SlowDown
            "expired_token" -> PollResult.Failed("Kode sudah kedaluwarsa. Coba login lagi.")
            "access_denied" -> PollResult.Failed("Login dibatalkan.")
            else -> PollResult.Failed(json.optString("error_description", "Login gagal."))
        }
    }

    fun fetchUser(token: String): GitHubUser {
        val json = request(url = USER_URL, method = "GET", token = token)
        return GitHubUser(
            login = json.getString("login"),
            name = json.optString("name").takeIf { it.isNotBlank() },
            avatarUrl = json.optString("avatar_url").takeIf { it.isNotBlank() },
            htmlUrl = json.optString("html_url").takeIf { it.isNotBlank() },
        )
    }

    private fun formEncode(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

    private fun request(
        url: String,
        method: String,
        token: String? = null,
        body: String? = null,
        accept: String = "application/vnd.github+json",
    ): JSONObject {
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
            if (code == 401) {
                throw GitHubApiException("Sesi login tidak valid. Silakan login ulang.", code)
            }
            if (code !in 200..299) {
                throw GitHubApiException("Permintaan gagal (HTTP $code)", code)
            }
            return try {
                JSONObject(text)
            } catch (e: Exception) {
                throw GitHubApiException("Respons GitHub tidak valid")
            }
        } finally {
            conn.disconnect()
        }
    }
}
