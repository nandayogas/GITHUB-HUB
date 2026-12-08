package com.githubhub.app.ui.profile

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.githubhub.app.data.GitHubApiException
import com.githubhub.app.data.GitHubAuthApi
import com.githubhub.app.data.GitHubUser
import com.githubhub.app.data.TokenStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ProfileUiState(
    val loading: Boolean = false,
    val user: GitHubUser? = null,
    val error: String? = null,
)

class ProfileViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = TokenStore(application)
    private val _state = MutableStateFlow(ProfileUiState())
    val state: StateFlow<ProfileUiState> = _state.asStateFlow()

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
                val user = withContext(Dispatchers.IO) { GitHubAuthApi.fetchUser(token) }
                _state.update { it.copy(loading = false, user = user) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: GitHubApiException) {
                _state.update { it.copy(loading = false, error = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, error = "Tidak bisa memuat profil. Cek koneksi internet.") }
            }
        }
    }
}
