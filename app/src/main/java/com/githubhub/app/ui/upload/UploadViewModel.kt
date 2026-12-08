package com.githubhub.app.ui.upload

import android.app.Application
import android.net.Uri
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.githubhub.app.data.AppSettings
import com.githubhub.app.data.GitHubApiException
import com.githubhub.app.data.GitHubGitApi
import com.githubhub.app.data.GitHubRepoApi
import com.githubhub.app.data.Repo
import com.githubhub.app.data.TokenStore
import com.githubhub.app.data.TreeEntry
import com.githubhub.app.data.UploadFile
import com.githubhub.app.data.UploadScanner
import com.githubhub.app.data.UploadSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Batas ukuran per file untuk dikirim lewat API (menjaga pemakaian RAM). Di atas ini perlu Git LFS. */
const val MAX_API_BYTES = 25L * 1024 * 1024
const val OVERSIZE_REASON = "Lebih dari 25 MB, perlu Git LFS"
private const val CONCURRENCY = 3

enum class ZipMode { EXTRACT, SINGLE_FILE }

enum class FileState { PENDING, UPLOADING, DONE, FAILED, SKIPPED }

data class FileStatus(val state: FileState, val reason: String? = null)

data class UploadUiState(
    val sourceLabel: String? = null,
    val scanning: Boolean = false,
    val files: List<UploadFile> = emptyList(),
    val skippedCount: Int = 0,
    val totalBytes: Long = 0L,
    val oversized: Set<String> = emptySet(),
    val zipMode: ZipMode = ZipMode.EXTRACT,
    val repos: List<Repo> = emptyList(),
    val reposLoading: Boolean = false,
    val selectedRepo: Repo? = null,
    val branches: List<String> = emptyList(),
    val selectedBranch: String? = null,
    val commitMessage: String = "Update project from Android",
    val existingPaths: Set<String> = emptySet(),
    val allowOverwrite: Boolean = false,
    val showOverwriteConfirm: Boolean = false,
    val uploading: Boolean = false,
    val statuses: Map<String, FileStatus> = emptyMap(),
    val message: String? = null,
    val error: String? = null,
)

/** File yang benar-benar akan dikirim, dengan aturan: ukuran dibatasi, dan file yang sudah ada hanya jika diizinkan timpa. */
fun UploadUiState.conflictPaths(): Set<String> =
    files.map { it.path }.filter { it in existingPaths }.toSet()

fun UploadUiState.targetFiles(): List<UploadFile> =
    files.filter { it.path !in oversized && (allowOverwrite || it.path !in existingPaths) }

class UploadViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val tokenStore = TokenStore(application)
    private val _state = MutableStateFlow(UploadUiState())
    val state: StateFlow<UploadUiState> = _state.asStateFlow()

    /** Blob yang sudah terkirim (path -> sha). Retry hanya mengirim file yang belum berhasil. */
    private val blobCache = ConcurrentHashMap<String, String>()
    private var uploadJob: Job? = null

    init {
        _state.value = _state.value.copy(commitMessage = AppSettings.commitMessage.value)
        loadRepos()
    }

    fun setZipMode(mode: ZipMode) = _state.update { it.copy(zipMode = mode) }

    fun setCommitMessage(text: String) = _state.update { it.copy(commitMessage = text) }

    fun requestOverwrite(enable: Boolean) {
        if (enable) {
            _state.update { it.copy(showOverwriteConfirm = true) }
        } else {
            _state.update { it.copy(allowOverwrite = false) }
        }
    }

    fun confirmOverwrite() = _state.update { it.copy(allowOverwrite = true, showOverwriteConfirm = false) }

    fun dismissOverwrite() = _state.update { it.copy(showOverwriteConfirm = false) }

    fun pickFolder(uri: Uri) = scan(UploadSource.Folder(uri))

    fun pickZip(uri: Uri) {
        val source = if (_state.value.zipMode == ZipMode.EXTRACT) {
            UploadSource.ZipExtracted(uri)
        } else {
            UploadSource.ZipSingle(uri)
        }
        scan(source)
    }

    private fun scan(source: UploadSource) {
        if (_state.value.scanning || _state.value.uploading) return
        viewModelScope.launch {
            _state.update { it.copy(scanning = true, error = null, message = null) }
            try {
                val result = withContext(Dispatchers.IO) { UploadScanner.scan(app, source) }
                blobCache.clear()
                val oversized = result.files.filter { it.size > MAX_API_BYTES }.map { it.path }.toSet()
                _state.update {
                    it.copy(
                        scanning = false,
                        sourceLabel = result.label,
                        files = result.files,
                        skippedCount = result.skipped,
                        totalBytes = result.totalBytes,
                        oversized = oversized,
                        statuses = emptyMap(),
                        allowOverwrite = false,
                    )
                }
                refreshExisting()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(scanning = false, error = "Gagal membaca sumber: ${e.message ?: "tidak diketahui"}") }
            }
        }
    }

    private fun loadRepos() {
        val token = tokenStore.getToken() ?: return
        viewModelScope.launch {
            _state.update { it.copy(reposLoading = true) }
            try {
                val repos = withContext(Dispatchers.IO) { GitHubRepoApi.listRepos(token) }
                _state.update { it.copy(reposLoading = false, repos = repos) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                _state.update { it.copy(reposLoading = false, error = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(reposLoading = false, error = "Tidak bisa memuat repository. Cek koneksi internet.") }
            }
        }
    }

    fun selectRepo(repo: Repo) {
        val token = tokenStore.getToken() ?: return
        if (_state.value.uploading) return
        viewModelScope.launch {
            _state.update {
                it.copy(
                    selectedRepo = repo,
                    branches = emptyList(),
                    selectedBranch = repo.defaultBranch,
                    existingPaths = emptySet(),
                    allowOverwrite = false,
                    error = null,
                    message = null,
                )
            }
            try {
                val owner = repo.fullName.substringBefore('/')
                val branches = withContext(Dispatchers.IO) { GitHubGitApi.listBranches(owner, repo.name, token) }
                // Repository kosong (tanpa branch) akan dibuat di branch default.
                val selected = when {
                    branches.isEmpty() || repo.defaultBranch in branches -> repo.defaultBranch
                    else -> branches.first()
                }
                _state.update { it.copy(branches = branches, selectedBranch = selected) }
                refreshExisting()
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                _state.update { it.copy(error = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(error = "Tidak bisa memuat branch. Cek koneksi internet.") }
            }
        }
    }

    fun selectBranch(branch: String) {
        if (_state.value.uploading) return
        _state.update { it.copy(selectedBranch = branch, existingPaths = emptySet(), allowOverwrite = false) }
        refreshExisting()
    }

    /** Membaca file yang sudah ada di branch tujuan, untuk mendeteksi file yang akan ditimpa. */
    private fun refreshExisting() {
        val s = _state.value
        val repo = s.selectedRepo ?: return
        val branch = s.selectedBranch ?: return
        val token = tokenStore.getToken() ?: return
        viewModelScope.launch {
            try {
                val owner = repo.fullName.substringBefore('/')
                val existing = withContext(Dispatchers.IO) {
                    val parent = GitHubGitApi.getBranchCommitSha(owner, repo.name, branch, token)
                        ?: return@withContext emptySet<String>()
                    val tree = GitHubGitApi.getCommitTreeSha(owner, repo.name, parent, token)
                    GitHubGitApi.listTreePaths(owner, repo.name, tree, token).keys
                }
                _state.update { it.copy(existingPaths = existing) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                _state.update { it.copy(error = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(error = "Tidak bisa membaca isi branch. Cek koneksi internet.") }
            }
        }
    }

    fun upload() {
        val s = _state.value
        if (s.uploading) return
        val repo = s.selectedRepo
        val branch = s.selectedBranch
        val token = tokenStore.getToken()
        if (repo == null || branch == null || token == null) {
            _state.update { it.copy(error = "Pilih repository dan branch terlebih dahulu.") }
            return
        }
        if (s.commitMessage.isBlank()) {
            _state.update { it.copy(error = "Commit message tidak boleh kosong.") }
            return
        }
        val targets = s.targetFiles()
        if (targets.isEmpty()) {
            _state.update { it.copy(error = "Tidak ada file yang bisa diunggah.") }
            return
        }

        val owner = repo.fullName.substringBefore('/')
        val branchesExist = s.branches.isNotEmpty()
        uploadJob = viewModelScope.launch {
            _state.update {
                it.copy(uploading = true, error = null, message = null, statuses = initialStatuses(s))
            }
            try {
                val ok = withContext(Dispatchers.IO) {
                    runPipeline(owner, repo.name, branch, token, s.commitMessage, targets, branchesExist)
                }
                if (ok) {
                    blobCache.clear()
                    _state.update {
                        it.copy(uploading = false, message = "Upload berhasil: ${targets.size} file ke ${repo.name} ($branch).")
                    }
                    refreshExisting()
                } else {
                    _state.update {
                        it.copy(
                            uploading = false,
                            error = "Sebagian file gagal dikirim. Tekan \"Coba lagi yang gagal\" untuk mengirim ulang.",
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                _state.update { it.copy(uploading = false, error = e.message) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(uploading = false, error = "Upload terhenti. Cek koneksi internet, lalu tekan Coba lagi.")
                }
            }
        }
    }

    private fun initialStatuses(s: UploadUiState): Map<String, FileStatus> {
        val conflicts = s.conflictPaths()
        val map = HashMap<String, FileStatus>()
        s.files.forEach { f ->
            map[f.path] = when {
                f.path in s.oversized -> FileStatus(FileState.FAILED, OVERSIZE_REASON)
                !s.allowOverwrite && f.path in conflicts -> FileStatus(FileState.SKIPPED, "Dilewati: sudah ada di repository")
                blobCache.containsKey(f.path) -> FileStatus(FileState.DONE)
                else -> FileStatus(FileState.PENDING)
            }
        }
        return map
    }

    private suspend fun runPipeline(
        owner: String,
        name: String,
        branch: String,
        token: String,
        message: String,
        targets: List<UploadFile>,
        branchesExist: Boolean,
    ): Boolean {
        val parent = GitHubGitApi.getBranchCommitSha(owner, name, branch, token)
        if (parent == null && branchesExist) {
            throw GitHubApiException("Branch \"$branch\" tidak ditemukan di repository.")
        }
        val baseTree = parent?.let { GitHubGitApi.getCommitTreeSha(owner, name, it, token) }

        // 1) Kirim setiap file sebagai blob (paralel, dibatasi, dengan retry).
        val gate = Semaphore(CONCURRENCY)
        coroutineScope {
            targets.map { file ->
                async {
                    if (blobCache.containsKey(file.path)) return@async
                    gate.withPermit {
                        setStatus(file.path, FileStatus(FileState.UPLOADING))
                        try {
                            val sha = withRetry {
                                val bytes = file.open().use { it.readBytes() }
                                GitHubGitApi.createBlob(owner, name, token, Base64.encodeToString(bytes, Base64.NO_WRAP))
                            }
                            blobCache[file.path] = sha
                            setStatus(file.path, FileStatus(FileState.DONE))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            setStatus(file.path, FileStatus(FileState.FAILED, e.message ?: "Gagal mengirim"))
                        }
                    }
                }
            }.awaitAll()
        }

        // 2) Commit hanya jika semua file berhasil, supaya repository tidak setengah jadi.
        if (targets.any { blobCache[it.path] == null }) return false

        val entries = targets.map { TreeEntry(it.path, blobCache.getValue(it.path)) }
        val tree = GitHubGitApi.createTree(owner, name, token, baseTree, entries)
        val commit = GitHubGitApi.createCommit(owner, name, token, message, tree, parent)
        GitHubGitApi.updateRef(owner, name, token, branch, commit, createIfMissing = parent == null)
        return true
    }

    private fun setStatus(path: String, status: FileStatus) {
        _state.update { it.copy(statuses = it.statuses + (path to status)) }
    }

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

    override fun onCleared() {
        uploadJob?.cancel()
        super.onCleared()
    }
}
