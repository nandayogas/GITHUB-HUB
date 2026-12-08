package com.githubhub.app.ui.history

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.githubhub.app.data.CommitDetail
import com.githubhub.app.data.CommitItem
import com.githubhub.app.data.GitHubApiException
import com.githubhub.app.data.GitHubCommitsApi
import com.githubhub.app.data.TokenStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class CommitsUiState(
    val branch: String? = null,
    val commits: List<CommitItem> = emptyList(),
    val page: Int = 0,
    val hasMore: Boolean = false,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val error: String? = null,
    val showDetail: Boolean = false,
    val detailLoading: Boolean = false,
    val detail: CommitDetail? = null,
    val detailError: String? = null,
)

class CommitsViewModel(
    application: Application,
    private val owner: String,
    private val repo: String,
) : AndroidViewModel(application) {

    private val tokenStore = TokenStore(application)
    private val _state = MutableStateFlow(CommitsUiState())
    val state: StateFlow<CommitsUiState> = _state.asStateFlow()

    fun setBranch(branch: String) {
        if (_state.value.branch == branch) return
        _state.update { CommitsUiState(branch = branch) }
        loadPage(1)
    }

    fun refresh() = loadPage(1)

    fun loadMore() {
        val s = _state.value
        if (s.hasMore && !s.loading && !s.loadingMore) loadPage(s.page + 1)
    }

    private fun loadPage(page: Int) {
        val branch = _state.value.branch ?: return
        val token = tokenStore.getToken()
        if (token == null) {
            _state.update { it.copy(error = "Belum login. Silakan login ulang.") }
            return
        }
        viewModelScope.launch {
            _state.update { it.copy(loading = page == 1, loadingMore = page > 1, error = null) }
            try {
                val items = withContext(Dispatchers.IO) {
                    GitHubCommitsApi.listCommits(owner, repo, branch, token, page)
                }
                _state.update {
                    it.copy(
                        loading = false,
                        loadingMore = false,
                        commits = if (page == 1) items else it.commits + items,
                        page = page,
                        hasMore = items.size == GitHubCommitsApi.PER_PAGE,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                _state.update { it.copy(loading = false, loadingMore = false, error = e.message) }
            } catch (e: Exception) {
                _state.update {
                    it.copy(loading = false, loadingMore = false, error = "Tidak bisa memuat riwayat commit. Cek koneksi internet.")
                }
            }
        }
    }

    fun openCommit(sha: String) {
        val token = tokenStore.getToken() ?: return
        _state.update { it.copy(showDetail = true, detailLoading = true, detail = null, detailError = null) }
        viewModelScope.launch {
            try {
                val detail = withContext(Dispatchers.IO) { GitHubCommitsApi.getCommit(owner, repo, sha, token) }
                _state.update { it.copy(detailLoading = false, detail = detail) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                _state.update { it.copy(detailLoading = false, detailError = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(detailLoading = false, detailError = "Tidak bisa memuat detail commit.") }
            }
        }
    }

    fun closeCommit() {
        _state.update { it.copy(showDetail = false, detail = null, detailError = null) }
    }
}
