package com.githubhub.app.ui.upload

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.lifecycle.viewModelScope
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.githubhub.app.data.AppSettings
import com.githubhub.app.data.GitHubApiException
import com.githubhub.app.data.GitHubGitApi
import com.githubhub.app.data.GitHubRepoApi
import com.githubhub.app.data.Repo
import com.githubhub.app.data.TokenStore
import com.githubhub.app.data.UploadFile
import com.githubhub.app.data.UploadScanner
import com.githubhub.app.data.UploadSource
import com.githubhub.app.data.UploadWorker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID
import java.util.concurrent.TimeUnit

/** File di atas ambang ini diunggah lewat Git LFS, supaya tidak memenuhi RAM. */
const val LFS_THRESHOLD_BYTES = 25L * 1024 * 1024
/** Batas keras GitHub untuk satu file di Git LFS. */
const val LFS_MAX_BYTES = 2L * 1024 * 1024 * 1024
const val OVERSIZE_REASON = "Lebih dari 2 GB, tidak bisa diunggah"

enum class ZipMode { EXTRACT, SINGLE_FILE }

enum class FileState { PENDING, UPLOADING, DONE, FAILED, SKIPPED }

data class FileStatus(val state: FileState, val reason: String? = null)

data class UploadUiState(
    val sourceLabel: String? = null,
    val sourceUri: String? = null,
    val sourceKind: String? = null,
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

/**
 * Upload dijalankan oleh [UploadWorker] (WorkManager), jadi tetap jalan saat app di-minimize.
 * ViewModel ini hanya menyiapkan pilihan dan menampilkan progres dari WorkInfo.
 */
class UploadViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application
    private val tokenStore = TokenStore(application)
    private val _state = MutableStateFlow(UploadUiState())
    val state: StateFlow<UploadUiState> = _state.asStateFlow()

    private val workLive: LiveData<List<WorkInfo>> =
        WorkManager.getInstance(app).getWorkInfosForUniqueWorkLiveData(UploadWorker.UNIQUE_NAME)
    private var latestWork: List<WorkInfo> = emptyList()
    private var activeWorkId: UUID? = null

    private val workObserver = Observer<List<WorkInfo>> { infos ->
        latestWork = infos
        // Setelah app dibuka ulang, ambil pekerjaan yang masih berjalan.
        if (activeWorkId == null) {
            activeWorkId = infos.firstOrNull { !it.state.isFinished }?.id
        }
        val info = infos.firstOrNull { it.id == activeWorkId } ?: return@Observer
        handleWork(info)
    }

    init {
        _state.value = _state.value.copy(commitMessage = AppSettings.commitMessage.value)
        workLive.observeForever(workObserver)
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
                val (uri, kind) = when (source) {
                    is UploadSource.Folder -> source.uri to UploadWorker.KIND_FOLDER
                    is UploadSource.ZipExtracted -> source.uri to UploadWorker.KIND_ZIP_EXTRACTED
                    is UploadSource.ZipSingle -> source.uri to UploadWorker.KIND_ZIP_SINGLE
                }
                persistAccess(uri)
                val result = withContext(Dispatchers.IO) { UploadScanner.scan(app, source) }
                val oversized = result.files.filter { it.size > LFS_MAX_BYTES }.map { it.path }.toSet()
                _state.update {
                    it.copy(
                        scanning = false,
                        sourceLabel = result.label,
                        sourceUri = uri.toString(),
                        sourceKind = kind,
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

    /** Izin akses dibuat permanen supaya worker bisa membaca sumber walaupun app sudah ditutup. */
    private fun persistAccess(uri: Uri) {
        try {
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            // Sumber ini tidak mendukung izin permanen. Upload tetap bisa jalan selama app dibuka.
        } catch (e: IllegalArgumentException) {
            // Sama seperti di atas.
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

    /** Menjadwalkan upload ke WorkManager. Tombol "Coba lagi" memakai fungsi yang sama. */
    fun upload() {
        val s = _state.value
        if (s.uploading) return
        val repo = s.selectedRepo
        val branch = s.selectedBranch
        val uri = s.sourceUri
        val kind = s.sourceKind
        if (repo == null || branch == null || uri == null || kind == null || tokenStore.getToken() == null) {
            _state.update { it.copy(error = "Pilih sumber, repository, dan branch terlebih dahulu.") }
            return
        }
        if (s.commitMessage.isBlank()) {
            _state.update { it.copy(error = "Commit message tidak boleh kosong.") }
            return
        }
        if (s.targetFiles().isEmpty()) {
            _state.update { it.copy(error = "Tidak ada file yang bisa diunggah.") }
            return
        }
        if (latestWork.any { !it.state.isFinished }) {
            _state.update { it.copy(error = "Upload sebelumnya masih berjalan.") }
            return
        }

        val request = OneTimeWorkRequestBuilder<UploadWorker>()
            .setInputData(
                workDataOf(
                    UploadWorker.KEY_KIND to kind,
                    UploadWorker.KEY_URI to uri,
                    UploadWorker.KEY_OWNER to repo.fullName.substringBefore('/'),
                    UploadWorker.KEY_REPO to repo.name,
                    UploadWorker.KEY_BRANCH to branch,
                    UploadWorker.KEY_MESSAGE to s.commitMessage,
                    UploadWorker.KEY_OVERWRITE to s.allowOverwrite,
                )
            )
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        activeWorkId = request.id
        WorkManager.getInstance(app)
            .enqueueUniqueWork(UploadWorker.UNIQUE_NAME, ExistingWorkPolicy.REPLACE, request)
        _state.update {
            it.copy(uploading = true, error = null, message = "Upload berjalan di background.", statuses = emptyMap())
        }
    }

    private fun handleWork(info: WorkInfo) {
        when (info.state) {
            WorkInfo.State.ENQUEUED, WorkInfo.State.BLOCKED -> _state.update {
                it.copy(uploading = true, message = "Menunggu giliran upload...")
            }
            WorkInfo.State.RUNNING -> {
                val done = info.progress.getInt(UploadWorker.KEY_DONE, 0)
                val total = info.progress.getInt(UploadWorker.KEY_TOTAL, 0)
                _state.update {
                    it.copy(
                        uploading = true,
                        message = if (total > 0) "Mengirim $done dari $total file..." else "Menyiapkan upload...",
                    )
                }
            }
            WorkInfo.State.SUCCEEDED -> {
                val text = info.outputData.getString(UploadWorker.KEY_RESULT)
                _state.update { it.copy(uploading = false, error = null, message = text) }
                refreshExisting()
            }
            WorkInfo.State.FAILED -> _state.update {
                it.copy(
                    uploading = false,
                    message = null,
                    error = info.outputData.getString(UploadWorker.KEY_ERROR)
                        ?: "Sebagian file gagal dikirim. Tekan \"Coba lagi\" untuk mengirim ulang.",
                )
            }
            WorkInfo.State.CANCELLED -> _state.update {
                it.copy(uploading = false, message = null, error = "Upload dibatalkan.")
            }
        }
    }

    override fun onCleared() {
        workLive.removeObserver(workObserver)
        super.onCleared()
    }
}
