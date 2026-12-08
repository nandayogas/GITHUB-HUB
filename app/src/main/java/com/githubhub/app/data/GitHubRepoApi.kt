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

    /** Membuat repository baru di akun yang sedang login. */
    fun createRepo(token: String, name: String, description: String?, isPrivate: Boolean): Repo {
        val body = JSONObject()
            .put("name", name)
            .put("private", isPrivate)
        if (!description.isNullOrBlank()) body.put("description", description)
        val json = GitHubHttp.parseObject(
            GitHubHttp.postJson("https://api.github.com/user/repos", token, body.toString())
        )
        return parseRepo(json)
    }

    /** Detail satu repository (termasuk default branch). */
    fun getRepo(owner: String, repo: String, token: String): Repo =
        parseRepo(GitHubHttp.parseObject(GitHubHttp.get("https://api.github.com/repos/$owner/$repo", token)))

    /** Ubah deskripsi dan/atau visibilitas. Parameter null berarti tidak diubah. */
    fun updateRepo(owner: String, repo: String, token: String, description: String?, isPrivate: Boolean?): Repo {
        val body = JSONObject()
        if (description != null) body.put("description", description)
        if (isPrivate != null) body.put("private", isPrivate)
        return parseRepo(
            GitHubHttp.parseObject(
                GitHubHttp.requestJson("PATCH", "https://api.github.com/repos/$owner/$repo", token, body.toString())
            )
        )
    }

    /** Menghapus repository permanen. Butuh scope delete_repo. */
    fun deleteRepo(owner: String, repo: String, token: String) {
        GitHubHttp.delete("https://api.github.com/repos/$owner/$repo", token)
    }

    internal fun parseRepo(o: JSONObject) = Repo(
        name = o.getString("name"),
        fullName = o.getString("full_name"),
        description = o.stringOrNull("description"),
        isPrivate = o.optBoolean("private"),
        defaultBranch = o.optString("default_branch", "main"),
        updatedAt = o.optString("updated_at"),
        stars = o.optInt("stargazers_count"),
        htmlUrl = o.optString("html_url"),
    )
}
