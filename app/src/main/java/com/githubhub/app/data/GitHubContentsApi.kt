package com.githubhub.app.data

import org.json.JSONObject
import java.net.URLEncoder
import java.util.Base64

data class ContentItem(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
    val sha: String,
)

/** Metadata file. [bytes] null jika GitHub tidak menyertakan isi (file lebih dari 1 MB). */
data class FileMeta(val sha: String, val size: Long, val bytes: ByteArray?)

/** Repository Contents API: baca, buat, ubah, dan hapus file satu per satu (satu commit per perubahan). */
object GitHubContentsApi {

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private fun baseUrl(owner: String, repo: String) = "https://api.github.com/repos/$owner/$repo/contents"

    private fun pathUrl(owner: String, repo: String, path: String): String {
        val encoded = path.split("/").filter { it.isNotEmpty() }.joinToString("/") { enc(it) }
        return if (encoded.isEmpty()) "${baseUrl(owner, repo)}/" else "${baseUrl(owner, repo)}/$encoded"
    }

    /** Isi sebuah folder. Folder di atas file, lalu urut nama. */
    fun listDir(owner: String, repo: String, path: String, branch: String, token: String): List<ContentItem> {
        val arr = GitHubHttp.parseArray(
            GitHubHttp.get("${pathUrl(owner, repo, path)}?ref=${enc(branch)}", token)
        )
        val items = (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            ContentItem(
                name = o.getString("name"),
                path = o.getString("path"),
                isDirectory = o.optString("type") == "dir",
                size = o.optLong("size"),
                sha = o.optString("sha"),
            )
        }
        return items.sortedWith(compareBy<ContentItem>({ !it.isDirectory }, { it.name.lowercase() }))
    }

    fun getFileMeta(owner: String, repo: String, path: String, branch: String, token: String): FileMeta {
        val json = GitHubHttp.parseObject(
            GitHubHttp.get("${pathUrl(owner, repo, path)}?ref=${enc(branch)}", token)
        )
        val raw = json.optString("content", "")
        val bytes = if (json.optString("encoding") == "base64" && raw.isNotEmpty()) {
            Base64.getMimeDecoder().decode(raw)
        } else {
            null
        }
        return FileMeta(sha = json.getString("sha"), size = json.optLong("size"), bytes = bytes)
    }

    fun getFileBytes(owner: String, repo: String, path: String, branch: String, token: String): ByteArray =
        GitHubHttp.getBytes("${pathUrl(owner, repo, path)}?ref=${enc(branch)}", token)

    /** Membuat (sha = null) atau mengubah (sha = sha lama) file. Mengembalikan sha baru. */
    fun putFile(
        owner: String,
        repo: String,
        path: String,
        branch: String,
        token: String,
        bytes: ByteArray,
        message: String,
        sha: String?,
    ): String {
        val body = JSONObject()
            .put("message", message)
            .put("content", Base64.getEncoder().encodeToString(bytes))
            .put("branch", branch)
        if (sha != null) body.put("sha", sha)
        val json = GitHubHttp.parseObject(
            GitHubHttp.requestJson("PUT", pathUrl(owner, repo, path), token, body.toString())
        )
        return json.getJSONObject("content").getString("sha")
    }

    fun deleteFile(
        owner: String,
        repo: String,
        path: String,
        branch: String,
        token: String,
        sha: String,
        message: String,
    ) {
        val body = JSONObject()
            .put("message", message)
            .put("sha", sha)
            .put("branch", branch)
        GitHubHttp.requestJson("DELETE", pathUrl(owner, repo, path), token, body.toString())
    }
}
