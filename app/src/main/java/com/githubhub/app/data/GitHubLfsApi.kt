package com.githubhub.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest

/** Pointer Git LFS. Yang masuk ke repository adalah teks ini, bukan isi file aslinya. */
data class LfsPointer(val oid: String, val size: Long) {
    fun toPointerText(): String =
        "version https://git-lfs.github.com/spec/v1\noid sha256:$oid\nsize $size\n"
}

/**
 * Upload file besar lewat Git LFS (batch API GitHub).
 * Isi file dialirkan (stream) dan tidak pernah dimuat utuh ke RAM.
 * Harus dipanggil dari thread IO.
 */
object GitHubLfsApi {

    private const val CONNECT_TIMEOUT = 15_000
    private const val READ_TIMEOUT = 120_000
    private const val LFS_JSON = "application/vnd.git-lfs+json"

    /** Memastikan objek ada di LFS repository (upload jika belum ada), lalu mengembalikan pointer-nya. */
    fun ensureObject(owner: String, repo: String, token: String, file: UploadFile): LfsPointer {
        val pointer = hashFile(file)
        val body = JSONObject()
            .put("operation", "upload")
            .put("transfers", JSONArray().put("basic"))
            .put("hash_algo", "sha256")
            .put("objects", JSONArray().put(JSONObject().put("oid", pointer.oid).put("size", pointer.size)))
        val response = JSONObject(
            postJson("https://github.com/$owner/$repo.git/info/lfs/objects/batch", token, body.toString(), null)
        )
        val obj = response.getJSONArray("objects").getJSONObject(0)
        obj.optJSONObject("error")?.let { err ->
            throw GitHubApiException("Git LFS: ${err.optString("message", "gagal")}", err.optInt("code", -1))
        }
        // Tidak ada "actions" berarti objek sudah ada di server, jadi tidak perlu upload lagi.
        val actions = obj.optJSONObject("actions") ?: return pointer
        actions.optJSONObject("upload")?.let { up ->
            putObject(up.getString("href"), up.optJSONObject("header"), file, pointer.size)
        }
        actions.optJSONObject("verify")?.let { v ->
            val verifyBody = JSONObject().put("oid", pointer.oid).put("size", pointer.size).toString()
            postJson(v.getString("href"), token, verifyBody, v.optJSONObject("header"))
        }
        return pointer
    }

    /** Hash SHA-256 dan ukuran, dibaca lewat stream. */
    private fun hashFile(file: UploadFile): LfsPointer {
        val digest = MessageDigest.getInstance("SHA-256")
        var size = 0L
        DigestInputStream(file.open(), digest).use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                size += n
            }
        }
        val hex = digest.digest().joinToString("") { "%02x".format(it) }
        return LfsPointer(hex, size)
    }

    private fun basicAuth(token: String): String =
        "Basic " + java.util.Base64.getEncoder().encodeToString("x-access-token:$token".toByteArray(Charsets.UTF_8))

    private fun postJson(url: String, token: String?, json: String, headers: JSONObject?): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = CONNECT_TIMEOUT
            readTimeout = READ_TIMEOUT
            doOutput = true
            setRequestProperty("Accept", LFS_JSON)
            setRequestProperty("Content-Type", LFS_JSON)
            setRequestProperty("User-Agent", "GitHubHub-Android")
            if (token != null && headers?.has("Authorization") != true) {
                setRequestProperty("Authorization", basicAuth(token))
            }
            headers?.let { h -> h.keys().forEach { k -> setRequestProperty(k, h.getString(k)) } }
        }
        try {
            conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            return readResponse(conn)
        } finally {
            conn.disconnect()
        }
    }

    /** Mengirim isi file ke URL upload yang diberikan GitHub. Dialirkan, tanpa memuat seluruh file. */
    private fun putObject(href: String, headers: JSONObject?, file: UploadFile, size: Long) {
        val conn = (URL(href).openConnection() as HttpURLConnection).apply {
            requestMethod = "PUT"
            connectTimeout = CONNECT_TIMEOUT
            readTimeout = READ_TIMEOUT
            doOutput = true
            setFixedLengthStreamingMode(size)
            setRequestProperty("User-Agent", "GitHubHub-Android")
            headers?.let { h -> h.keys().forEach { k -> setRequestProperty(k, h.getString(k)) } }
        }
        try {
            file.open().use { input ->
                conn.outputStream.use { out -> input.copyTo(out, 64 * 1024) }
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                val text = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw GitHubApiException("Upload Git LFS gagal (HTTP $code). ${lfsMessage(text)}", code)
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun readResponse(conn: HttpURLConnection): String {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
        if (code !in 200..299) {
            val message = when (code) {
                401 -> "Sesi login tidak valid. Silakan login ulang."
                403 -> "Akses Git LFS ditolak. Mungkin kuota LFS akun sudah habis."
                else -> lfsMessage(text).ifEmpty { "Permintaan Git LFS gagal (HTTP $code)" }
            }
            throw GitHubApiException(message, code)
        }
        return text
    }

    private fun lfsMessage(text: String): String =
        try {
            JSONObject(text).optString("message")
        } catch (e: Exception) {
            ""
        }
}

/** Aturan Git LFS di .gitattributes. Hanya menambah baris untuk file besar, tidak mengubah baris lain. */
object GitAttributes {

    fun withLfsRules(current: String, paths: List<String>): String {
        val existingLines = current.lines().map { it.trim() }.toSet()
        val toAdd = paths.map { ruleFor(it) }.distinct().filter { it !in existingLines }
        if (toAdd.isEmpty()) return current
        val base = if (current.isEmpty() || current.endsWith("\n")) current else current + "\n"
        return base + toAdd.joinToString("\n", postfix = "\n")
    }

    private fun ruleFor(path: String): String = "${pattern(path)} filter=lfs diff=lfs merge=lfs -text"

    /** Karakter glob di nama file di-escape, dan pola yang mengandung spasi diberi tanda kutip. */
    private fun pattern(path: String): String {
        val escaped = buildString {
            for (c in path) {
                if (c in "*?[]\\#!\"") append('\\')
                append(c)
            }
        }
        return if (path.contains(' ') || path.contains('\t')) "\"$escaped\"" else escaped
    }
}
