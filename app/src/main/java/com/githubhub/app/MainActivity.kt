package com.githubhub.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.githubhub.app.ui.navigation.AppNav
import com.githubhub.app.ui.theme.GitHubHubTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            GitHubHubTheme {
                AppNav()
            }
        }
    }
}
