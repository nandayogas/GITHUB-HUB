package com.githubhub.app.ui.explorer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.githubhub.app.data.GitHubApiException
import com.githubhub.app.data.GitHubContentsApi
import com.githubhub.app.data.TokenStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Batas ukuran file yang bisa dibuka untuk diedit di app. */
const val MAX_EDIT_BYTES = 1L * 1024 * 1024

/** Ekstensi file yang dianggap teks dan bisa diedit. */
val TEXT_EXTENSIONS = setOf(
    "gd", "kt", "java", "html", "css", "js", "json", "txt", "md", "py", "xml",
    "godot", "tscn", "tres", "gdshader", "cfg", "ini", "yml", "yaml", "csv", "sh",
    "gitignore", "gitattributes", "import", "cs", "toml",
)

fun isTextFile(path: String): Boolean =
    path.substringAfterLast('/').substringAfterLast('.', "").lowercase() in TEXT_EXTENSIONS

data class EditorUiState(
    val loading: Boolean = true,
    val editable: Boolean = false,
    val text: String = "",
    val original: String = "",
    val sha: String? = null,
    val saving: Boolean = false,
    val note: String? = null,
    val error: String? = null,
    val message: String? = null,
) {
    val dirty: Boolean get() = editable && text != original
}

class FileEditorViewModel(
    application: Application,
    private val owner: String,
    private val repo: String,
    private val branch: String,
    private val path: String,
) : AndroidViewModel(application) {

    private val tokenStore = TokenStore(application)
    private val _state = MutableStateFlow(EditorUiState())
    val state: StateFlow<EditorUiState> = _state.asStateFlow()

    init {
        load()
    }

    private fun token(): String =
        tokenStore.getToken() ?: throw GitHubApiException("Belum login. Silakan login ulang.")

    private fun load() {
        if (!isTextFile(path)) {
            _state.value = EditorUiState(
                loading = false,
                note = "Bukan file teks, jadi tidak bisa diedit. Gunakan Unduh dari daftar file.",
            )
            return
        }
        viewModelScope.launch {
            try {
                val meta = withContext(Dispatchers.IO) {
                    GitHubContentsApi.getFileMeta(owner, repo, path, branch, token())
                }
                val bytes = meta.bytes
                if (bytes == null || meta.size > MAX_EDIT_BYTES) {
                    _state.value = EditorUiState(
                        loading = false,
                        sha = meta.sha,
                        note = "File terlalu besar untuk diedit di app (lebih dari 1 MB). Gunakan Unduh.",
                    )
                    return@launch
                }
                val text = String(bytes, Charsets.UTF_8)
                _state.value = EditorUiState(
                    loading = false,
                    editable = true,
                    text = text,
                    original = text,
                    sha = meta.sha,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, error = (e as? GitHubApiException)?.message ?: "Gagal memuat file.")
                }
            }
        }
    }

    fun onTextChange(text: String) {
        _state.update { it.copy(text = text, message = null) }
    }

    fun save() {
        val s = _state.value
        if (!s.dirty || s.saving) return
        val sha = s.sha ?: return
        val content = s.text
        viewModelScope.launch {
            _state.update { it.copy(saving = true, error = null, message = null) }
            try {
                val newSha = withContext(Dispatchers.IO) {
                    GitHubContentsApi.putFile(
                        owner, repo, path, branch, token(),
                        content.toByteArray(Charsets.UTF_8),
                        "Update ${path.substringAfterLast('/')}",
                        sha,
                    )
                }
                _state.update { it.copy(saving = false, sha = newSha, original = content, message = "Tersimpan.") }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                val msg = if (e.code == 409 || e.code == 422) {
                    "File sudah berubah di GitHub. Tutup editor lalu buka lagi sebelum menyimpan."
                } else {
                    e.message ?: "Gagal menyimpan."
                }
                _state.update { it.copy(saving = false, error = msg) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, error = "Gagal menyimpan. Cek koneksi internet.") }
            }
        }
    }
}
