package com.githubhub.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** sha null berarti path itu dihapus dari tree (dengan base_tree). */
data class TreeEntry(val path: String, val sha: String?)

/**
 * Git Data API: blob -> tree -> commit -> ref.
 * Dengan base_tree, file lain di repository tetap utuh (tidak ada yang terhapus).
 * Harus dipanggil dari thread IO.
 */
object GitHubGitApi {

    private fun repoUrl(owner: String, repo: String) = "https://api.github.com/repos/$owner/$repo"

    private fun encodeRef(branch: String): String =
        branch.split("/").joinToString("/") { URLEncoder.encode(it, "UTF-8").replace("+", "%20") }

    fun listBranches(owner: String, repo: String, token: String): List<String> {
        val names = mutableListOf<String>()
        for (page in 1..10) {
            val arr = GitHubHttp.parseArray(
                GitHubHttp.get("${repoUrl(owner, repo)}/branches?per_page=100&page=$page", token)
            )
            for (i in 0 until arr.length()) names.add(arr.getJSONObject(i).getString("name"))
            if (arr.length() < 100) break
        }
        return names
    }

    /** SHA commit terakhir pada branch, atau null jika repository kosong atau branch belum ada. */
    fun getBranchCommitSha(owner: String, repo: String, branch: String, token: String): String? =
        try {
            GitHubHttp.parseObject(GitHubHttp.get("${repoUrl(owner, repo)}/git/ref/heads/${encodeRef(branch)}", token))
                .getJSONObject("object")
                .getString("sha")
        } catch (e: GitHubApiException) {
            if (e.code == 404 || e.code == 409) null else throw e
        }

    fun getCommitTreeSha(owner: String, repo: String, commitSha: String, token: String): String =
        GitHubHttp.parseObject(GitHubHttp.get("${repoUrl(owner, repo)}/git/commits/$commitSha", token))
            .getJSONObject("tree")
            .getString("sha")

    /**
     * Semua path file di tree (path -> sha blob).
     * Gagal jika GitHub memotong hasilnya, supaya deteksi file yang ditimpa tidak meleset.
     */
    fun listTreePaths(owner: String, repo: String, treeSha: String, token: String): Map<String, String> {
        val json = GitHubHttp.parseObject(
            GitHubHttp.get("${repoUrl(owner, repo)}/git/trees/$treeSha?recursive=1", token)
        )
        if (json.optBoolean("truncated")) {
            throw GitHubApiException("Repository terlalu besar untuk dibaca penuh. Upload dibatalkan demi keamanan.")
        }
        val tree = json.getJSONArray("tree")
        val out = HashMap<String, String>()
        for (i in 0 until tree.length()) {
            val item = tree.getJSONObject(i)
            if (item.optString("type") == "blob") out[item.getString("path")] = item.getString("sha")
        }
        return out
    }

    fun getBlobText(owner: String, repo: String, sha: String, token: String): String {
        val json = GitHubHttp.parseObject(GitHubHttp.get("${repoUrl(owner, repo)}/git/blobs/$sha", token))
        val raw = json.getString("content")
        return String(java.util.Base64.getMimeDecoder().decode(raw), Charsets.UTF_8)
    }

    fun createBlob(owner: String, repo: String, token: String, base64Content: String): String {
        val body = JSONObject().put("content", base64Content).put("encoding", "base64")
        return GitHubHttp.parseObject(
            GitHubHttp.postJson("${repoUrl(owner, repo)}/git/blobs", token, body.toString())
        ).getString("sha")
    }

    fun createTree(owner: String, repo: String, token: String, baseTree: String?, entries: List<TreeEntry>): String {
        val tree = JSONArray()
        entries.forEach { e ->
            tree.put(
                JSONObject()
                    .put("path", e.path)
                    .put("mode", "100644")
                    .put("type", "blob")
                    .put("sha", e.sha ?: JSONObject.NULL)
            )
        }
        val body = JSONObject().put("tree", tree)
        if (baseTree != null) body.put("base_tree", baseTree)
        return GitHubHttp.parseObject(
            GitHubHttp.postJson("${repoUrl(owner, repo)}/git/trees", token, body.toString())
        ).getString("sha")
    }

    /**
     * Menghapus satu folder beserta seluruh isinya dalam SATU commit.
     * Mengembalikan jumlah file yang dihapus.
     */
    fun deleteFolder(
        owner: String,
        repo: String,
        token: String,
        branch: String,
        folderPath: String,
        message: String,
    ): Int {
        val parent = getBranchCommitSha(owner, repo, branch, token)
            ?: throw GitHubApiException("Branch \"$branch\" tidak ditemukan di repository.")
        val baseTree = getCommitTreeSha(owner, repo, parent, token)
        val prefix = "$folderPath/"
        val entries = listTreePaths(owner, repo, baseTree, token).keys
            .filter { it.startsWith(prefix) }
            .map { TreeEntry(it, null) }
        if (entries.isEmpty()) throw GitHubApiException("Folder tidak ditemukan atau sudah kosong.")
        val tree = createTree(owner, repo, token, baseTree, entries)
        val commit = createCommit(owner, repo, token, message, tree, parent)
        updateRef(owner, repo, token, branch, commit, createIfMissing = false)
        return entries.size
    }

    fun createCommit(
        owner: String,
        repo: String,
        token: String,
        message: String,
        treeSha: String,
        parentSha: String?,
    ): String {
        val parents = JSONArray()
        if (parentSha != null) parents.put(parentSha)
        val body = JSONObject()
            .put("message", message)
            .put("tree", treeSha)
            .put("parents", parents)
        return GitHubHttp.parseObject(
            GitHubHttp.postJson("${repoUrl(owner, repo)}/git/commits", token, body.toString())
        ).getString("sha")
    }

    fun updateRef(
        owner: String,
        repo: String,
        token: String,
        branch: String,
        commitSha: String,
        createIfMissing: Boolean,
    ) {
        if (createIfMissing) {
            val body = JSONObject().put("ref", "refs/heads/$branch").put("sha", commitSha)
            GitHubHttp.postJson("${repoUrl(owner, repo)}/git/refs", token, body.toString())
        } else {
            val body = JSONObject().put("sha", commitSha).put("force", false)
            GitHubHttp.requestJson(
                "PATCH",
                "${repoUrl(owner, repo)}/git/refs/heads/${encodeRef(branch)}",
                token,
                body.toString(),
            )
        }
    }
}
