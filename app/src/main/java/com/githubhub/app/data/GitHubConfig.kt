package com.githubhub.app.data

object GitHubConfig {
    // Client ID dari OAuth App (Device Flow). Client ID bersifat publik.
    // JANGAN menaruh client secret di file ini.
    const val CLIENT_ID = "Ov23lidQrpNg72lkauJ7"

    // Scope minimal: repo untuk membaca/menulis repository, read:user untuk profil.
    const val SCOPE = "repo read:user"
}
