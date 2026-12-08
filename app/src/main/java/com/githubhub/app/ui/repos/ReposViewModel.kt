package com.githubhub.app.ui.repos

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.githubhub.app.data.GitHubApiException
import com.githubhub.app.data.GitHubRepoApi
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

data class ReposUiState(
    val loading: Boolean = false,
    val repos: List<Repo> = emptyList(),
    val error: String? = null,
)

class ReposViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = TokenStore(application)
    private val _state = MutableStateFlow(ReposUiState())
    val state: StateFlow<ReposUiState> = _state.asStateFlow()

    init {
        refresh()
        viewModelScope.launch {
            RepoChanges.version.drop(1).collect { refresh() }
        }
    }

    fun refresh() {
        if (_state.value.loading) return
        val token = tokenStore.getToken()
        if (token == null) {
            _state.update { it.copy(error = "Belum login. Silakan login ulang.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = true, error = null) }
            try {
                val repos = withContext(Dispatchers.IO) { GitHubRepoApi.listRepos(token) }
                _state.value = ReposUiState(repos = repos)
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                _state.update { it.copy(loading = false, error = e.message) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, error = "Tidak bisa memuat repository. Cek koneksi internet.")
                }
            }
        }
    }
}
