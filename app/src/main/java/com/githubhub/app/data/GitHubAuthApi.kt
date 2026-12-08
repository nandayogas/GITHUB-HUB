package com.githubhub.app.data

import java.net.URLEncoder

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
    val bio: String? = null,
    val publicRepos: Int = 0,
    val followers: Int = 0,
    val following: Int = 0,
    val company: String? = null,
    val location: String? = null,
    val blog: String? = null,
)

/** Harus dipanggil dari thread IO (lihat AuthViewModel). */
object GitHubAuthApi {

    private const val DEVICE_CODE_URL = "https://github.com/login/device/code"
    private const val ACCESS_TOKEN_URL = "https://github.com/login/oauth/access_token"
    private const val USER_URL = "https://api.github.com/user"
    private const val GRANT_TYPE = "urn:ietf:params:oauth:grant-type:device_code"

    fun requestDeviceCode(): DeviceCodeResponse {
        val json = GitHubHttp.parseObject(
            GitHubHttp.postForm(
                DEVICE_CODE_URL,
                formEncode("client_id" to GitHubConfig.CLIENT_ID, "scope" to GitHubConfig.SCOPE),
            )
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
        val json = GitHubHttp.parseObject(
            GitHubHttp.postForm(
                ACCESS_TOKEN_URL,
                formEncode(
                    "client_id" to GitHubConfig.CLIENT_ID,
                    "device_code" to deviceCode,
                    "grant_type" to GRANT_TYPE,
                ),
            )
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
        val json = GitHubHttp.parseObject(GitHubHttp.get(USER_URL, token))
        return GitHubUser(
            login = json.getString("login"),
            name = json.stringOrNull("name"),
            avatarUrl = json.stringOrNull("avatar_url"),
            htmlUrl = json.stringOrNull("html_url"),
            bio = json.stringOrNull("bio"),
            publicRepos = json.optInt("public_repos", 0),
            followers = json.optInt("followers", 0),
            following = json.optInt("following", 0),
            company = json.stringOrNull("company"),
            location = json.stringOrNull("location"),
            blog = json.stringOrNull("blog"),
        )
    }

    private fun formEncode(vararg pairs: Pair<String, String>): String =
        pairs.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
}
