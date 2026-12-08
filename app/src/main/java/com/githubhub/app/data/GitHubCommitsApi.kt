package com.githubhub.app.data

import org.json.JSONObject
import java.net.URLEncoder

data class CommitItem(
    val sha: String,
    val message: String,
    val authorName: String,
    val authorLogin: String?,
    val date: String,
    val htmlUrl: String?,
)

data class ChangedFile(
    val filename: String,
    val status: String,
    val additions: Int,
    val deletions: Int,
)

data class CommitDetail(
    val item: CommitItem,
    val files: List<ChangedFile>,
)

object GitHubCommitsApi {
    const val PER_PAGE = 30

    fun listCommits(owner: String, repo: String, branch: String, token: String, page: Int): List<CommitItem> {
        val encoded = URLEncoder.encode(branch, "UTF-8").replace("+", "%20")
        val url = "https://api.github.com/repos/$owner/$repo/commits?sha=$encoded&per_page=$PER_PAGE&page=$page"
        val array = try {
            GitHubHttp.parseArray(GitHubHttp.get(url, token))
        } catch (e: GitHubApiException) {
            // Repo kosong (409) atau branch belum ada (404): riwayat dianggap kosong.
            if (e.code == 409 || e.code == 404) return emptyList()
            throw e
        }
        return (0 until array.length()).map { parseItem(array.getJSONObject(it)) }
    }

    fun getCommit(owner: String, repo: String, sha: String, token: String): CommitDetail {
        val json = GitHubHttp.parseObject(
            GitHubHttp.get("https://api.github.com/repos/$owner/$repo/commits/$sha", token)
        )
        val filesArray = json.optJSONArray("files")
        val files = if (filesArray == null) {
            emptyList()
        } else {
            (0 until filesArray.length()).map {
                val f = filesArray.getJSONObject(it)
                ChangedFile(
                    filename = f.getString("filename"),
                    status = f.optString("status", "modified"),
                    additions = f.optInt("additions", 0),
                    deletions = f.optInt("deletions", 0),
                )
            }
        }
        return CommitDetail(parseItem(json), files)
    }

    private fun parseItem(o: JSONObject): CommitItem {
        val commit = o.getJSONObject("commit")
        val author = commit.getJSONObject("author")
        return CommitItem(
            sha = o.getString("sha"),
            message = commit.getString("message"),
            authorName = author.optString("name", "unknown"),
            authorLogin = o.optJSONObject("author")?.stringOrNull("login"),
            date = author.optString("date", ""),
            htmlUrl = o.stringOrNull("html_url"),
        )
    }
}
