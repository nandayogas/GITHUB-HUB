package com.githubhub.app.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.githubhub.app.data.ActivityItem
import com.githubhub.app.data.GitHubActivityApi
import com.githubhub.app.data.GitHubApiException
import com.githubhub.app.data.GitHubAuthApi
import com.githubhub.app.data.GitHubRepoApi
import com.githubhub.app.data.GitHubUser
import com.githubhub.app.data.Repo
import com.githubhub.app.data.RepoChanges
import com.githubhub.app.data.TokenStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class HomeUiState(
    val loading: Boolean = false,
    val user: GitHubUser? = null,
    val repos: List<Repo> = emptyList(),
    val commitCount: Int? = null,
    val activity: List<ActivityItem> = emptyList(),
    val error: String? = null,
    val showCreate: Boolean = false,
    val creating: Boolean = false,
    val createError: String? = null,
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = TokenStore(application)
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    private data class Loaded(
        val user: GitHubUser,
        val repos: List<Repo>,
        val commitCount: Int?,
        val activity: List<ActivityItem>,
    )

    init {
        load()
        viewModelScope.launch {
            RepoChanges.version.drop(1).collect { load() }
        }
    }

    fun load() {
        if (_state.value.loading) return
        val token = tokenStore.getToken()
        if (token == null) {
            _state.update { it.copy(error = "Belum login. Silakan login ulang.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val loaded = withContext(Dispatchers.IO) {
                    val user = GitHubAuthApi.fetchUser(token)
                    val repos = GitHubRepoApi.listRepos(token)
                    // Statistik tambahan boleh gagal tanpa menggagalkan seluruh dashboard.
                    val commits = runCatching { GitHubActivityApi.fetchCommitCount(user.login, token) }.getOrNull()
                    val activity = runCatching { GitHubActivityApi.fetchActivity(user.login, token) }
                        .getOrDefault(emptyList())
                    Loaded(user, repos, commits, activity)
                }
                _state.update {
                    it.copy(
                        loading = false,
                        user = loaded.user,
                        repos = loaded.repos,
                        commitCount = loaded.commitCount,
                        activity = loaded.activity,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                _state.update { it.copy(loading = false, error = e.message) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, error = "Tidak bisa memuat dashboard. Cek koneksi internet.")
                }
            }
        }
    }

    fun openCreate() = _state.update { it.copy(showCreate = true, createError = null) }

    fun closeCreate() = _state.update { it.copy(showCreate = false, createError = null) }

    fun createRepo(name: String, description: String, isPrivate: Boolean) {
        if (_state.value.creating) return
        val token = tokenStore.getToken() ?: run {
            _state.update { it.copy(createError = "Belum login. Silakan login ulang.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(creating = true, createError = null) }
            try {
                val repo = withContext(Dispatchers.IO) {
                    GitHubRepoApi.createRepo(token, name, description.ifBlank { null }, isPrivate)
                }
                _state.update {
                    it.copy(
                        creating = false,
                        showCreate = false,
                        repos = listOf(repo) + it.repos,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                _state.update { it.copy(creating = false, createError = e.message) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(creating = false, createError = "Gagal membuat repository. Cek koneksi internet.")
                }
            }
        }
    }
}
