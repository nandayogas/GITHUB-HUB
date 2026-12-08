package com.githubhub.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.githubhub.app.data.AppSettings
import com.githubhub.app.ui.auth.AuthViewModel
import com.githubhub.app.ui.auth.LoginScreen
import com.githubhub.app.ui.navigation.AppNav
import com.githubhub.app.ui.theme.GitHubHubTheme
import com.githubhub.app.ui.theme.Pink

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        setContent {
            GitHubHubTheme {
                val authViewModel: AuthViewModel = viewModel()
                val state by authViewModel.state.collectAsState()

                when {
                    state.checking -> Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(color = Pink)
                    }
                    state.user != null -> AppNav(onLogout = authViewModel::logout)
                    else -> LoginScreen(
                        state = state,
                        onLogin = authViewModel::startLogin,
                        onCancel = authViewModel::cancelLogin,
                    )
                }
            }
        }
    }
}
