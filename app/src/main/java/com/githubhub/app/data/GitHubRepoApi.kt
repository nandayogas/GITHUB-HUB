package com.githubhub.app.data

import org.json.JSONObject

data class Repo(
    val name: String,
    val fullName: String,
    val description: String?,
    val isPrivate: Boolean,
    val defaultBranch: String,
    val updatedAt: String,
    val stars: Int,
    val htmlUrl: String,
)

/** Harus dipanggil dari thread IO. */
object GitHubRepoApi {

    private const val PER_PAGE = 100
    private const val MAX_PAGES = 20

    /** Mengambil semua repository yang bisa diakses akun (milik sendiri, kolaborator, organisasi). */
    fun listRepos(token: String): List<Repo> {
        val result = mutableListOf<Repo>()
        for (page in 1..MAX_PAGES) {
            val url = "https://api.github.com/user/repos" +
                "?per_page=$PER_PAGE&page=$page&sort=updated" +
                "&affiliation=owner,collaborator,organization_member"
            val items = GitHubHttp.parseArray(GitHubHttp.get(url, token))
            for (i in 0 until items.length()) {
                result.add(parseRepo(items.getJSONObject(i)))
            }
            if (items.length() < PER_PAGE) break
        }
        return result
    }

    private fun parseRepo(o: JSONObject) = Repo(
        name = o.getString("name"),
        fullName = o.getString("full_name"),
        description = if (o.isNull("description")) null else o.getString("description").takeIf { it.isNotBlank() },
        isPrivate = o.optBoolean("private"),
        defaultBranch = o.optString("default_branch", "main"),
        updatedAt = o.optString("updated_at"),
        stars = o.optInt("stargazers_count"),
        htmlUrl = o.optString("html_url"),
    )
}
