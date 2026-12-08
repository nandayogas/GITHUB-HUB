package com.githubhub.app.ui.activity

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.githubhub.app.data.ActivityItem
import com.githubhub.app.data.GitHubActivityApi
import com.githubhub.app.data.GitHubApiException
import com.githubhub.app.data.GitHubAuthApi
import com.githubhub.app.data.TokenStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ActivityUiState(
    val loading: Boolean = false,
    val items: List<ActivityItem> = emptyList(),
    val error: String? = null,
)

class ActivityViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = TokenStore(application)
    private val _state = MutableStateFlow(ActivityUiState())
    val state: StateFlow<ActivityUiState> = _state.asStateFlow()

    init {
        load()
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
                val items = withContext(Dispatchers.IO) {
                    val login = GitHubAuthApi.fetchUser(token).login
                    GitHubActivityApi.fetchActivity(login, token, 50)
                }
                _state.update { it.copy(loading = false, items = items) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                _state.update { it.copy(loading = false, error = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = "Tidak bisa memuat aktivitas. Cek koneksi internet.") }
            }
        }
    }
}
