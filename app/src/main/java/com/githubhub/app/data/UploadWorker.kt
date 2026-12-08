package com.githubhub.app.data

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.githubhub.app.ui.upload.LFS_MAX_BYTES
import com.githubhub.app.ui.upload.LFS_THRESHOLD_BYTES
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * Upload project di background. Berjalan sebagai foreground service (tipe dataSync)
 * supaya tetap hidup saat app di-minimize. Input hanya berisi data primitif.
 * Token dibaca dari TokenStore, tidak pernah disimpan di WorkManager.
 * File di atas [LFS_THRESHOLD_BYTES] diunggah lewat Git LFS, dan .gitattributes diperbarui
 * dalam commit yang sama.
 */
class UploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val tokenStore = TokenStore(context)

    override suspend fun doWork(): Result =
        try {
            runUpload()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            // Error seperti OutOfMemoryError harus berakhir sebagai "gagal", bukan crash.
            // Kalau tidak, WorkManager menjalankan ulang pekerjaan ini setiap app dibuka.
            fail("Upload berhenti karena error: ${e.javaClass.simpleName}")
        }

    private suspend fun runUpload(): Result {
        AppSettings.init(applicationContext)
        val token = tokenStore.getToken() ?: return fail("Belum login. Silakan login ulang.")
        val kind = inputData.getString(KEY_KIND)
        val uriString = inputData.getString(KEY_URI)
        val owner = inputData.getString(KEY_OWNER)
        val repo = inputData.getString(KEY_REPO)
        val branch = inputData.getString(KEY_BRANCH)
        val message = inputData.getString(KEY_MESSAGE)
        if (kind == null || uriString == null || owner == null || repo == null || branch == null || message == null) {
            return fail("Data upload tidak lengkap.")
        }
        val overwrite = inputData.getBoolean(KEY_OVERWRITE, false)
        val source = toSource(kind, Uri.parse(uriString)) ?: return fail("Sumber upload tidak valid.")

        ensureChannel()
        try {
            setForeground(ForegroundInfo(NOTIF_ID, buildProgress("Menyiapkan upload...", 0, 0)))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Tanpa notifikasi foreground, upload tetap jalan.
        }

        return try {
            val scan = withContext(Dispatchers.IO) { UploadScanner.scan(applicationContext, source) }

            val (parent, baseTree, existingTree) = withContext(Dispatchers.IO) {
                val parentSha = GitHubGitApi.getBranchCommitSha(owner, repo, branch, token)
                if (parentSha == null && GitHubGitApi.listBranches(owner, repo, token).isNotEmpty()) {
                    throw GitHubApiException("Branch \"$branch\" tidak ditemukan di repository.")
                }
                val treeSha = parentSha?.let { GitHubGitApi.getCommitTreeSha(owner, repo, it, token) }
                val tree: Map<String, String> =
                    treeSha?.let { GitHubGitApi.listTreePaths(owner, repo, it, token) } ?: emptyMap()
                Triple(parentSha, treeSha, tree)
            }

            // Di atas 2 GB dilewati. File yang sudah ada dilewati kecuali pengguna mengizinkan timpa.
            val targets = scan.files.filter { f ->
                f.size <= LFS_MAX_BYTES && (overwrite || f.path !in existingTree.keys)
            }
            if (targets.isEmpty()) return fail("Tidak ada file yang bisa diunggah.")

            val total = targets.size
            val done = AtomicInteger(0)
            val blobs = ConcurrentHashMap<String, String>()
            val lfsPaths = ConcurrentHashMap.newKeySet<String>()
            val gate = Semaphore(CONCURRENCY)

            coroutineScope {
                targets.map { file ->
                    async(Dispatchers.IO) {
                        gate.withPermit {
                            try {
                                val sha = withRetry {
                                    val content = if (file.size > LFS_THRESHOLD_BYTES) {
                                        val pointer = GitHubLfsApi.ensureObject(owner, repo, token, file)
                                        lfsPaths.add(file.path)
                                        pointer.toPointerText().toByteArray(Charsets.UTF_8)
                                    } else {
                                        file.open().use { it.readBytes() }
                                    }
                                    GitHubGitApi.createBlob(owner, repo, token, Base64.encodeToString(content, Base64.NO_WRAP))
                                }
                                blobs[file.path] = sha
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                // Dihitung sebagai gagal di bawah. File lain tetap dikirim.
                            } catch (e: OutOfMemoryError) {
                                // File terlalu besar untuk memori perangkat. Dihitung gagal, file lain tetap dikirim.
                            }
                            val d = done.incrementAndGet()
                            setProgress(workDataOf(KEY_DONE to d, KEY_TOTAL to total))
                            updateProgressNotification("Mengirim file $d dari $total", d, total)
                        }
                    }
                }.awaitAll()
            }

            // Commit hanya dibuat jika semua file berhasil, supaya repository tidak setengah jadi.
            val failed = targets.count { !blobs.containsKey(it.path) }
            if (failed > 0) return failOrRetry("$failed file gagal dikirim.")

            // Jika ada file LFS, aturan di .gitattributes ikut diperbarui dalam commit yang sama.
            if (lfsPaths.isNotEmpty()) {
                val (current, updated) = withContext(Dispatchers.IO) {
                    val ownAttr = targets.firstOrNull { it.path == GITATTRIBUTES }
                    val existingSha = existingTree[GITATTRIBUTES]
                    val currentText = when {
                        ownAttr != null -> ownAttr.open().use { it.readBytes() }.toString(Charsets.UTF_8)
                        existingSha != null -> GitHubGitApi.getBlobText(owner, repo, existingSha, token)
                        else -> ""
                    }
                    Pair(currentText, GitAttributes.withLfsRules(currentText, lfsPaths.sorted()))
                }
                if (updated != current) {
                    val attrSha = withContext(Dispatchers.IO) {
                        GitHubGitApi.createBlob(
                            owner, repo, token,
                            Base64.encodeToString(updated.toByteArray(Charsets.UTF_8), Base64.NO_WRAP),
                        )
                    }
                    blobs[GITATTRIBUTES] = attrSha
                }
            }

            withContext(Dispatchers.IO) {
                val entries = blobs.map { (path, sha) -> TreeEntry(path, sha) }
                val newTree = GitHubGitApi.createTree(owner, repo, token, baseTree, entries)
                val commit = GitHubGitApi.createCommit(owner, repo, token, message, newTree, parent)
                GitHubGitApi.updateRef(owner, repo, token, branch, commit, createIfMissing = parent == null)
            }

            val lfsNote = if (lfsPaths.isNotEmpty()) " (${lfsPaths.size} lewat Git LFS)" else ""
            val summary = "Upload berhasil: $total file ke $repo ($branch).$lfsNote"
            if (AppSettings.notifyUpload.value) notifyDone(summary)
            Result.success(workDataOf(KEY_RESULT to summary))
        } catch (e: CancellationException) {
            throw e
        } catch (e: GitHubApiException) {
            fail(e.message ?: "Upload gagal.")
        } catch (e: Exception) {
            failOrRetry("Upload terhenti. Cek koneksi internet.")
        }
    }

    private fun toSource(kind: String, uri: Uri): UploadSource? = when (kind) {
        KIND_FOLDER -> UploadSource.Folder(uri)
        KIND_ZIP_EXTRACTED -> UploadSource.ZipExtracted(uri)
        KIND_ZIP_SINGLE -> UploadSource.ZipSingle(uri)
        else -> null
    }

    private fun fail(message: String): Result =
        Result.failure(workDataOf(KEY_ERROR to message))

    /** Coba ulang otomatis (dengan jeda naik) sampai batas percobaan, lalu gagal. */
    private fun failOrRetry(message: String): Result =
        if (runAttemptCount < MAX_ATTEMPTS - 1) Result.retry() else fail(message)

    private suspend fun <T> withRetry(times: Int = 3, block: suspend () -> T): T {
        var last: Exception? = null
        repeat(times) { attempt ->
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                last = e
                // Error klien (selain 429) tidak ada gunanya diulang.
                if (e is GitHubApiException && e.code in 400..499 && e.code != 429) throw e
                delay(1000L shl attempt)
            }
        }
        throw last ?: IllegalStateException("Gagal mengirim")
    }

    private fun ensureChannel() {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Upload project", NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun buildProgress(text: String, done: Int, total: Int): Notification =
        NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle("Mengunggah project")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(total, done, total == 0)
            .build()

    private fun updateProgressNotification(text: String, done: Int, total: Int) {
        try {
            NotificationManagerCompat.from(applicationContext)
                .notify(NOTIF_ID, buildProgress(text, done, total))
        } catch (e: SecurityException) {
            // Izin notifikasi belum diberikan. Upload tetap jalan.
        }
    }

    private fun notifyDone(text: String) {
        try {
            val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_upload_done)
                .setContentTitle("GITHUB HUB")
                .setContentText(text)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(applicationContext).notify(NOTIF_DONE_ID, notification)
        } catch (e: SecurityException) {
            // Izin notifikasi belum diberikan.
        }
    }

    companion object {
        const val UNIQUE_NAME = "github_hub_upload"

        const val KEY_KIND = "kind"
        const val KEY_URI = "uri"
        const val KEY_OWNER = "owner"
        const val KEY_REPO = "repo"
        const val KEY_BRANCH = "branch"
        const val KEY_MESSAGE = "message"
        const val KEY_OVERWRITE = "overwrite"
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_RESULT = "result"
        const val KEY_ERROR = "error"

        const val KIND_FOLDER = "folder"
        const val KIND_ZIP_EXTRACTED = "zip_extracted"
        const val KIND_ZIP_SINGLE = "zip_single"

        private const val GITATTRIBUTES = ".gitattributes"
        private const val CHANNEL_ID = "upload_project"
        private const val NOTIF_ID = 4101
        private const val NOTIF_DONE_ID = 4102
        private const val MAX_ATTEMPTS = 3
        // 1 file sekaligus: setiap file dimuat penuh ke memori (lalu Base64 dan JSON), jadi paralel bisa kehabisan memori.
        private const val CONCURRENCY = 1
    }
}
