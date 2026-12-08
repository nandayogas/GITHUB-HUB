package com.githubhub.app.data

import org.json.JSONObject
import java.net.URLEncoder

data class ActivityItem(
    val title: String,
    val subtitle: String?,
    val createdAt: String,
)

/** Harus dipanggil dari thread IO. */
object GitHubActivityApi {

    /** Jumlah commit yang ditulis (author) oleh akun, dari GitHub commit search. */
    fun fetchCommitCount(login: String, token: String): Int {
        val query = URLEncoder.encode("author:$login", "UTF-8")
        val json = GitHubHttp.parseObject(
            GitHubHttp.get("https://api.github.com/search/commits?q=$query&per_page=1", token)
        )
        return json.optInt("total_count", 0)
    }

    /** Aktivitas terbaru akun, dari events pengguna. */
    fun fetchActivity(login: String, token: String, limit: Int = 10): List<ActivityItem> {
        val events = GitHubHttp.parseArray(
            GitHubHttp.get("https://api.github.com/users/$login/events?per_page=30", token)
        )
        val out = mutableListOf<ActivityItem>()
        for (i in 0 until events.length()) {
            if (out.size >= limit) break
            val e = events.getJSONObject(i)
            val repo = e.optJSONObject("repo")?.optString("name").orEmpty()
            val payload = e.optJSONObject("payload")
            val createdAt = e.optString("created_at")
            out.add(
                when (e.optString("type")) {
                    "PushEvent" -> ActivityItem("Push ke $repo", commitMessage(payload), createdAt)
                    "CreateEvent" -> ActivityItem("Membuat ${refLabel(payload)} di $repo", null, createdAt)
                    "DeleteEvent" -> ActivityItem("Menghapus ${refLabel(payload)} di $repo", null, createdAt)
                    "ForkEvent" -> ActivityItem("Fork $repo", null, createdAt)
                    "WatchEvent" -> ActivityItem("Memberi bintang $repo", null, createdAt)
                    "PullRequestEvent" -> ActivityItem(
                        "Pull request di $repo",
                        payload?.optJSONObject("pull_request")?.optString("title")?.takeIf { it.isNotBlank() },
                        createdAt,
                    )
                    else -> ActivityItem(
                        e.optString("type").removeSuffix("Event") + " di $repo",
                        null,
                        createdAt,
                    )
                }
            )
        }
        return out
    }

    private fun commitMessage(payload: JSONObject?): String? {
        val commits = payload?.optJSONArray("commits") ?: return null
        if (commits.length() == 0) return null
        return commits.getJSONObject(0)
            .optString("message")
            .lineSequence()
            .firstOrNull()
            ?.takeIf { it.isNotBlank() }
    }

    private fun refLabel(payload: JSONObject?): String =
        when (payload?.optString("ref_type")) {
            "repository" -> "repository"
            "branch" -> "branch"
            "tag" -> "tag"
            else -> "ref"
        }
}
