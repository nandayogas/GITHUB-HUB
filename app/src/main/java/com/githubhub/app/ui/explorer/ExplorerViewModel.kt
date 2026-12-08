package com.githubhub.app.ui.explorer

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.githubhub.app.data.ContentItem
import com.githubhub.app.data.GitHubApiException
import com.githubhub.app.data.GitHubContentsApi
import com.githubhub.app.data.GitHubGitApi
import com.githubhub.app.data.GitHubRepoApi
import com.githubhub.app.data.TokenStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class NewKind { FILE, FOLDER }

data class ExplorerUiState(
    val branch: String? = null,
    val branches: List<String> = emptyList(),
    val path: String = "",
    val items: List<ContentItem> = emptyList(),
    val loading: Boolean = false,
    val busy: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val newKind: NewKind? = null,
    val pendingDelete: ContentItem? = null,
)

class ExplorerViewModel(
    application: Application,
    private val owner: String,
    private val repo: String,
) : AndroidViewModel(application) {

    private val app = application
    private val tokenStore = TokenStore(application)
    private val _state = MutableStateFlow(ExplorerUiState())
    val state: StateFlow<ExplorerUiState> = _state.asStateFlow()

    private var pendingDownloadPath: String? = null

    init {
        loadRepo()
    }

    private fun token(): String =
        tokenStore.getToken() ?: throw GitHubApiException("Belum login. Silakan login ulang.")

    private fun failWith(e: Exception, fallback: String) {
        _state.update {
            it.copy(
                loading = false,
                busy = false,
                newKind = null,
                pendingDelete = null,
                error = (e as? GitHubApiException)?.message ?: fallback,
            )
        }
    }

    private fun loadRepo() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val token = token()
                val info = withContext(Dispatchers.IO) { GitHubRepoApi.getRepo(owner, repo, token) }
                val branches = withContext(Dispatchers.IO) { GitHubGitApi.listBranches(owner, repo, token) }
                val branch = if (branches.isEmpty() || info.defaultBranch in branches) {
                    info.defaultBranch
                } else {
                    branches.first()
                }
                _state.update { it.copy(branch = branch, branches = branches) }
                loadList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failWith(e, "Tidak bisa memuat repository. Cek koneksi internet.")
            }
        }
    }

    private fun loadList() {
        val s = _state.value
        val branch = s.branch ?: return
        val path = s.path
        viewModelScope.launch {
            // Repository kosong: belum ada isi yang bisa dibaca.
            if (s.branches.isEmpty()) {
                _state.update { it.copy(loading = false, items = emptyList()) }
                return@launch
            }
            _state.update { it.copy(loading = true, error = null) }
            try {
                val items = withContext(Dispatchers.IO) {
                    GitHubContentsApi.listDir(owner, repo, path, branch, token())
                }
                _state.update { it.copy(loading = false, items = items) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failWith(e, "Tidak bisa memuat isi folder. Cek koneksi internet.")
            }
        }
    }

    fun refresh() = loadList()

    fun open(item: ContentItem) {
        if (!item.isDirectory) return
        _state.update { it.copy(path = item.path) }
        loadList()
    }

    /** Pindah ke path tertentu (dipakai breadcrumb). Path kosong = root. */
    fun jumpTo(path: String) {
        if (path == _state.value.path) return
        _state.update { it.copy(path = path) }
        loadList()
    }

    fun up() = jumpTo(_state.value.path.substringBeforeLast('/', ""))

    fun selectBranch(branch: String) {
        if (_state.value.busy || branch == _state.value.branch) return
        _state.update { it.copy(branch = branch, path = "", items = emptyList()) }
        loadList()
    }

    fun showNew(kind: NewKind) = _state.update { it.copy(newKind = kind, error = null) }

    fun dismissNew() = _state.update { it.copy(newKind = null) }

    fun createNew(name: String) {
        val clean = name.trim()
        val kind = _state.value.newKind ?: return
        val branch = _state.value.branch ?: return
        if (clean.isEmpty() || clean.contains('/') || clean == "." || clean == "..") {
            _state.update { it.copy(error = "Nama tidak valid.") }
            return
        }
        val base = _state.value.path
        val fullPath = listOf(base, clean).filter { it.isNotEmpty() }.joinToString("/")
        // Git tidak menyimpan folder kosong, jadi folder baru dibuat dengan file .gitkeep.
        val target = if (kind == NewKind.FOLDER) "$fullPath/.gitkeep" else fullPath

        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null, newKind = null) }
            try {
                withContext(Dispatchers.IO) {
                    GitHubContentsApi.putFile(owner, repo, target, branch, token(), ByteArray(0), "Create $target", null)
                }
                _state.update { it.copy(busy = false, message = "Dibuat: $clean") }
                loadList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failWith(e, "Gagal membuat. Cek koneksi internet.")
            }
        }
    }

    fun requestDelete(item: ContentItem) = _state.update { it.copy(pendingDelete = item) }

    fun dismissDelete() = _state.update { it.copy(pendingDelete = null) }

    fun confirmDelete() {
        val item = _state.value.pendingDelete ?: return
        val branch = _state.value.branch ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            try {
                withContext(Dispatchers.IO) {
                    GitHubContentsApi.deleteFile(owner, repo, item.path, branch, token(), item.sha, "Delete ${item.path}")
                }
                _state.update { it.copy(busy = false, pendingDelete = null, message = "Dihapus: ${item.name}") }
                loadList()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failWith(e, "Gagal menghapus. Cek koneksi internet.")
            }
        }
    }

    /** Dipanggil sebelum dialog simpan file dibuka. */
    fun prepareDownload(item: ContentItem) {
        pendingDownloadPath = item.path
    }

    fun saveDownload(uri: Uri?) {
        val path = pendingDownloadPath ?: return
        pendingDownloadPath = null
        if (uri == null) return
        val branch = _state.value.branch ?: return
        viewModelScope.launch {
            _state.update { it.copy(busy = true, error = null, message = null) }
            try {
                withContext(Dispatchers.IO) {
                    val bytes = GitHubContentsApi.getFileBytes(owner, repo, path, branch, token())
                    val out = app.contentResolver.openOutputStream(uri)
                        ?: throw GitHubApiException("Tidak bisa menyimpan file ke lokasi itu.")
                    out.use { it.write(bytes) }
                }
                _state.update { it.copy(busy = false, message = "Berhasil diunduh.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failWith(e, "Gagal mengunduh. Cek koneksi internet.")
            }
        }
    }
}
