package com.githubhub.app.ui.auth

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.githubhub.app.data.GitHubApiException
import com.githubhub.app.data.GitHubAuthApi
import com.githubhub.app.data.GitHubUser
import com.githubhub.app.data.PollResult
import com.githubhub.app.data.TokenStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class AuthUiState(
    val checking: Boolean = false,
    val loggingIn: Boolean = false,
    val userCode: String? = null,
    val verificationUri: String? = null,
    val error: String? = null,
    val user: GitHubUser? = null,
)

class AuthViewModel(application: Application) : AndroidViewModel(application) {

    private val tokenStore = TokenStore(application)
    private var loginJob: Job? = null

    private val _state = MutableStateFlow(AuthUiState(checking = tokenStore.getToken() != null))
    val state: StateFlow<AuthUiState> = _state.asStateFlow()

    init {
        val token = tokenStore.getToken()
        if (token != null) {
            viewModelScope.launch {
                try {
                    val user = withContext(Dispatchers.IO) { GitHubAuthApi.fetchUser(token) }
                    _state.value = AuthUiState(user = user)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: GitHubApiException) {
                    if (e.code == 401) tokenStore.clear()
                    _state.value = AuthUiState(error = e.message)
                } catch (e: Exception) {
                    // Jaringan bermasalah: token tetap disimpan, pengguna bisa coba lagi.
                    _state.value = AuthUiState(error = "Tidak bisa terhubung ke GitHub. Cek koneksi internet.")
                }
            }
        }
    }

    fun startLogin() {
        if (_state.value.loggingIn) return
        loginJob = viewModelScope.launch {
            _state.update { it.copy(loggingIn = true, error = null) }
            try {
                val device = withContext(Dispatchers.IO) { GitHubAuthApi.requestDeviceCode() }
                _state.update { it.copy(userCode = device.userCode, verificationUri = device.verificationUri) }

                var intervalMs = device.interval * 1000L
                val deadline = System.currentTimeMillis() + device.expiresIn * 1000L

                while (System.currentTimeMillis() < deadline) {
                    delay(intervalMs)
                    val result = withContext(Dispatchers.IO) { GitHubAuthApi.pollForToken(device.deviceCode) }
                    when (result) {
                        is PollResult.Success -> {
                            tokenStore.saveToken(result.accessToken)
                            val user = withContext(Dispatchers.IO) { GitHubAuthApi.fetchUser(result.accessToken) }
                            _state.value = AuthUiState(user = user)
                            return@launch
                        }
                        PollResult.Pending -> Unit
                        PollResult.SlowDown -> intervalMs += 5_000L
                        is PollResult.Failed -> {
                            _state.value = AuthUiState(error = result.reason)
                            return@launch
                        }
                    }
                }
                _state.value = AuthUiState(error = "Kode sudah kedaluwarsa. Coba login lagi.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.value = AuthUiState(error = e.message ?: "Gagal terhubung ke GitHub.")
            }
        }
    }

    fun cancelLogin() {
        loginJob?.cancel()
        _state.value = AuthUiState()
    }

    fun logout() {
        loginJob?.cancel()
        tokenStore.clear()
        _state.value = AuthUiState()
    }
}
