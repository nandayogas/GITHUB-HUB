package com.githubhub.app.data

object GitHubConfig {
    // Client ID dari OAuth App (Device Flow). Client ID bersifat publik.
    // JANGAN menaruh client secret di file ini.
    const val CLIENT_ID = "Ov23lidQrpNg72lkauJ7"

    // Scope: repo (baca/tulis repository), read:user (profil), delete_repo (hapus repository).
    const val SCOPE = "repo read:user delete_repo"
}
